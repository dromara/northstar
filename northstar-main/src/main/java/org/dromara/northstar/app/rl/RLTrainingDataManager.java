package org.dromara.northstar.app.rl;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.dromara.northstar.common.IDataSource;
import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.gateway.IContract;

import lombok.extern.slf4j.Slf4j;

/**
 * RL 训练数据管理器：行情数据从数据源按周分页流式拉取并落地为本地 CSV（不整段驻留内存），训练阶段只读 CSV。
 *
 * 目录布局：{@code <data-root>/<taskId>/<unifiedSymbol>.csv}（每合约一个文件）。
 * 写入先落 {@code .tmp} 再原子改名，保证「文件存在即数据完整」，
 * 程序重启后已落盘的合约可直接跳过加载（断点续传）。
 *
 * 跨任务复用：新建任务加载数据时，可复用同模型历史任务已落盘的 CSV——
 * 旧数据首日不晚于本任务训练起始日即视为可复用（更早的头部数据加载时按起始日过滤）；
 * 旧数据末日早于今天时仅补全缺失尾部，不重复拉取已有部分。
 */
@Slf4j
public class RLTrainingDataManager {

	/** 已落盘 CSV 的数据区间（首/末数据行的 actionDay 与末行 actionTimestamp） */
	public record CsvRange(LocalDate firstDay, LocalDate lastDay, long lastTs) {
	}

	private static final String CSV_HEADER = String.join(",",
			"actionDay", "actionTime", "tradingDay", "actionTimestamp",
			"open", "high", "low", "close",
			"openInterest", "openInterestDelta", "volume", "volumeDelta",
			"turnover", "turnoverDelta", "preOpenInterest", "preClosePrice", "preSettlePrice");

	private static final String TMP_SUFFIX = ".tmp";

	private final Path dataRoot;

	public RLTrainingDataManager(Path dataRoot) {
		this.dataRoot = dataRoot;
	}

	/** 任务的最终 CSV 存在即视为该合约数据已就绪（.tmp 半截文件不算） */
	public boolean dataExists(String taskId, String unifiedSymbol) {
		return Files.isRegularFile(csvFile(taskId, unifiedSymbol));
	}

	/**
	 * 删除任务的整个数据目录（任务删除时调用；目录不存在为正常情况）。
	 * 删除失败抛异常而非静默吞掉：调用方据此中止后续操作，避免记录已删、数据残留的不一致状态。
	 *
	 * @param taskName 任务展示名（模型名+版本），仅用于日志/异常信息，路径仍按 taskId 定位
	 */
	public void deleteTaskData(String taskId, String taskName) {
		Path taskDir = dataRoot.resolve(taskId);
		if (!Files.isDirectory(taskDir)) {
			return;
		}
		try (var stream = Files.walk(taskDir)) {
			for (Path p : stream.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(p);
			}
		} catch (IOException e) {
			throw new UncheckedIOException("清理 RL 任务 " + taskName + " 数据目录失败: " + taskDir, e);
		}
	}

	/**
	 * 从数据源按周分页拉取 [startDate, 今天] 的 M1 数据并流式写入 CSV（原子改名）。
	 * 每拉一页立即写盘，堆内只保留单页数据，峰值内存与历史长度解耦。
	 *
	 * @param taskName 任务展示名（模型名+版本），仅用于日志，路径与文件仍按 taskId 命名
	 * @return 落盘的 bar 数
	 */
	public int fetchAndSave(IContract ic, LocalDate startDate, String taskId, String taskName) throws IOException {
		Path tmp = csvFile(taskId, ic.contract().unifiedSymbol() + TMP_SUFFIX);
		Path target = csvFile(taskId, ic.contract().unifiedSymbol());
		Files.createDirectories(tmp.getParent());
		int total;
		try (BufferedWriter writer = Files.newBufferedWriter(tmp)) {
			writer.write(CSV_HEADER);
			writer.newLine();
			total = streamPagesToCsv(ic, startDate, LocalDate.now(), Long.MIN_VALUE, writer);
		}
		try {
			Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		}
		log.info("RL 任务 {} 合约 {} 数据落盘：{} 根 M1 bar -> {}", taskName, ic.contract().unifiedSymbol(), total, target);
		return total;
	}

	/**
	 * 按周分页拉取 [startDate, endDate] 内且 actionTimestamp 大于 minTsExclusive 的 M1 数据并逐页写入 CSV。
	 * 页内按时间排序（数据源不保证顺序）；各分页时间区间互不重叠且游标递增，
	 * 排序后的分页顺序拼接即全局升序。请求截止日前连续 4 个空页会导致数据完整性不明，必须终止并报错。
	 *
	 * @param minTsExclusive 增量去重水位：只写入时间戳大于该值的 bar（复用旧数据补全尾部时滤掉重叠部分）
	 * @return 写入的 bar 总数
	 */
	private int streamPagesToCsv(IContract ic, LocalDate startDate, LocalDate endDate, long minTsExclusive,
			BufferedWriter writer) throws IOException {
		int total = 0;
		LocalDate cursor = startDate;
		int emptyStreak = 0;
		IDataSource dataSource = ic.dataSource();
		while (!cursor.isAfter(endDate) && emptyStreak < 4) {
			List<Bar> data = dataSource.getData(ic.contract(), Interval.M1, cursor, cursor.plusDays(6));
			if (data == null || data.isEmpty()) {
				emptyStreak++;
			} else {
				emptyStreak = 0;
				// 数据源可能返回不可变列表，拷贝后再排序
				List<Bar> page = new ArrayList<>(data);
				page.sort(Comparator.comparingLong(Bar::actionTimestamp));
				for (Bar bar : page) {
					if (bar.actionTimestamp() > minTsExclusive) {
						writer.write(toCsvLine(bar));
						writer.newLine();
						total++;
					}
				}
			}
			cursor = cursor.plusWeeks(1);
		}
		if (emptyStreak >= 4 && !cursor.isAfter(endDate)) {
			String message = "RL 合约 %s 在请求截止日 %s 前连续 4 个空页，数据完整性无法确认"
					.formatted(ic.contract().unifiedSymbol(), endDate);
			log.error(message);
			throw new IllegalStateException(message);
		}
		return total;
	}

	/**
	 * 探测已落盘 CSV 的数据区间（首/末数据行的 actionDay 与末行 actionTimestamp）。
	 * 末行从文件尾部反向读取，避免全文件扫描。文件不存在或仅表头时返回 null。
	 */
	public CsvRange probeRange(String taskId, String unifiedSymbol) throws IOException {
		Path csv = csvFile(taskId, unifiedSymbol);
		if (!Files.isRegularFile(csv)) {
			return null;
		}
		String firstLine = null;
		try (BufferedReader reader = Files.newBufferedReader(csv)) {
			String header = reader.readLine();
			if (!CSV_HEADER.equals(header)) {
				// 列结构与当前版本不一致（跨版本演进）：不可复用，返回 null 让调用方回退全量拉取
				return null;
			}
			String line;
			while (firstLine == null && (line = reader.readLine()) != null) {
				if (!line.isBlank()) {
					firstLine = line;
				}
			}
		}
		String lastLine = lastNonBlankLine(csv);
		if (firstLine == null || lastLine == null) {
			return null;
		}
		String[] first = firstLine.split(",", -1);
		String[] last = lastLine.split(",", -1);
		return new CsvRange(LocalDate.parse(first[0]), LocalDate.parse(last[0]), Long.parseLong(last[3]));
	}

	/** 从文件尾部反向读取最后一个非空行（单行文件或末行超长时退化为全量扫描） */
	private static String lastNonBlankLine(Path csv) throws IOException {
		try (FileChannel channel = FileChannel.open(csv, StandardOpenOption.READ)) {
			long size = channel.size();
			int chunk = (int) Math.min(size, 8192);
			if (chunk == 0) {
				return null;
			}
			ByteBuffer buffer = ByteBuffer.allocate(chunk);
			channel.position(size - chunk);
			channel.read(buffer);
			byte[] bytes = buffer.array();
			// 去掉末尾空白（换行/回车/空格）
			int end = chunk;
			while (end > 0 && Character.isWhitespace(bytes[end - 1])) {
				end--;
			}
			if (end == 0) {
				return null;
			}
			// '\n' 不会出现在 UTF-8 多字节字符内部，按字节反向查找是安全的
			int newline = -1;
			for (int i = end - 1; i >= 0; i--) {
				if (bytes[i] == '\n') {
					newline = i;
					break;
				}
			}
			if (newline < 0) {
				// 整个 chunk 只有一行：文件过小或末行超长，退化为全量扫描取最后一行
				try (BufferedReader reader = Files.newBufferedReader(csv)) {
					String line = null, last = null;
					while ((line = reader.readLine()) != null) {
						if (!line.isBlank()) {
							last = line;
						}
					}
					return last;
				}
			}
			return new String(bytes, newline + 1, end - newline - 1, StandardCharsets.UTF_8);
		}
	}

	/**
	 * 复用同模型历史任务的数据文件并补全缺口，结果落地为本任务的 CSV（原子改名）。
	 *
	 * 调用方需先用 {@link #probeRange} 确认旧数据首日不晚于本任务训练起始日。
	 * 旧数据已覆盖 [startDate, 今天] 时整文件复制；否则拼入旧数据（早于 startDate 的头部行裁剪）
	 * 并从旧数据末日续拉至今天（按时间戳去重，重叠部分不重复写入）。
	 *
	 * @param range 源文件数据区间（{@link #probeRange} 的返回值）
	 * @return 落盘的 bar 数
	 */
	public int reuseFrom(String taskId, String taskName, IContract ic, LocalDate startDate, String sourceTaskId,
			CsvRange range) throws IOException {
		String unifiedSymbol = ic.contract().unifiedSymbol();
		Path source = csvFile(sourceTaskId, unifiedSymbol);
		Path target = csvFile(taskId, unifiedSymbol);
		Files.createDirectories(target.getParent());
		LocalDate today = LocalDate.now();
		if (!range.lastDay().isBefore(today)) {
			// 旧数据已覆盖到最新：整文件复制（头部早于 startDate 的数据无害，加载时按起始日过滤）。
			// 先落 .tmp 再原子改名：复制中途源文件被删/写失败不得留下半截的目标 CSV（文件存在即完整）
			Path tmp = csvFile(taskId, unifiedSymbol + TMP_SUFFIX);
			int total = copyCsvData(source, tmp);
			moveIntoPlace(tmp, target);
			log.info("RL 任务 {} 合约 {} 复用任务 {} 数据（完整覆盖）：{} 根 M1 bar -> {}",
					taskName, unifiedSymbol, sourceTaskId, total, target);
			return total;
		}
		Path tmp = csvFile(taskId, unifiedSymbol + TMP_SUFFIX);
		int total;
		try (BufferedWriter writer = Files.newBufferedWriter(tmp);
				BufferedReader reader = Files.newBufferedReader(source)) {
			writer.write(CSV_HEADER);
			writer.newLine();
			total = 0;
			long lastTs = Long.MIN_VALUE;
			reader.readLine();	// 源文件表头
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isBlank()) {
					continue;
				}
				String[] f = line.split(",", -1);
				if (LocalDate.parse(f[0]).isBefore(startDate)) {
					continue;
				}
				long ts = Long.parseLong(f[3]);
				if (ts > lastTs) {
					writer.write(line);
					writer.newLine();
					lastTs = ts;
					total++;
				}
			}
			// 旧数据末日早于今天：从末日所在周续拉补全尾部，时间戳去重滤掉重叠部分
			total += streamPagesToCsv(ic, range.lastDay(), today, lastTs, writer);
		}
		moveIntoPlace(tmp, target);
		log.info("RL 任务 {} 合约 {} 复用任务 {} 数据并补全尾部[{}, {}]：{} 根 M1 bar -> {}",
				taskName, unifiedSymbol, sourceTaskId, range.lastDay(), today, total, target);
		return total;
	}

	/** 整文件复制 CSV（含表头），返回数据行数 */
	private static int copyCsvData(Path source, Path target) throws IOException {
		int count = 0;
		try (BufferedReader reader = Files.newBufferedReader(source);
				BufferedWriter writer = Files.newBufferedWriter(target)) {
			String line;
			while ((line = reader.readLine()) != null) {
				writer.write(line);
				writer.newLine();
				if (!line.isBlank()) {
					count++;
				}
			}
		}
		return Math.max(0, count - 1);	// 去掉表头
	}

	/** 原子改名落盘（不支持原子移动的文件系统退化为普通替换） */
	private static void moveIntoPlace(Path tmp, Path target) throws IOException {
		try {
			Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/** 读取 CSV 还原为时间升序的 Bar 列表（interval=M1、channelType=PLAYBACK） */
	public List<Bar> load(String taskId, Contract contract) throws IOException {
		return load(taskId, contract, Integer.MAX_VALUE);
	}

	/** 按配额流式读取 CSV，超过上限时在分配更多列表元素前快速失败 */
	public List<Bar> load(String taskId, Contract contract, int maxBars) throws IOException {
		if(maxBars <= 0) {
			throw new IllegalArgumentException("装载配额必须大于0");
		}
		Path csv = csvFile(taskId, contract.unifiedSymbol());
		if (!Files.isRegularFile(csv)) {
			throw new IllegalStateException("合约 %s 数据文件不存在，请先加载数据: %s".formatted(contract.unifiedSymbol(), csv));
		}
		List<Bar> bars = new ArrayList<>();
		try (BufferedReader reader = Files.newBufferedReader(csv)) {
			String line = reader.readLine();	// 表头
			while ((line = reader.readLine()) != null) {
				if (!line.isBlank()) {
					if(bars.size() >= maxBars) {
						throw new IllegalStateException("合约 %s 数据量超出装载上限 %d 根，请缩短训练时段或减少合约"
								.formatted(contract.unifiedSymbol(), maxBars));
					}
					bars.add(fromCsvLine(line, contract));
				}
			}
		}
		bars.sort(Comparator.comparingLong(Bar::actionTimestamp));
		return bars;
	}

	private Path csvFile(String taskId, String fileName) {
		return dataRoot.resolve(taskId).resolve(fileName + (fileName.endsWith(TMP_SUFFIX) ? "" : ".csv"));
	}

	private static String toCsvLine(Bar b) {
		return String.join(",",
				b.actionDay().toString(),
				b.actionTime().toString(),
				b.tradingDay().toString(),
				Long.toString(b.actionTimestamp()),
				Double.toString(b.openPrice()),
				Double.toString(b.highPrice()),
				Double.toString(b.lowPrice()),
				Double.toString(b.closePrice()),
				Long.toString(b.openInterest()),
				Integer.toString(b.openInterestDelta()),
				Double.toString(b.volume()),
				Double.toString(b.volumeDelta()),
				Double.toString(b.turnover()),
				Double.toString(b.turnoverDelta()),
				Long.toString(b.preOpenInterest()),
				Double.toString(b.preClosePrice()),
				Double.toString(b.preSettlePrice()));
	}

	private static Bar fromCsvLine(String line, Contract contract) {
		String[] f = line.split(",", -1);
		if (f.length != 17) {
			throw new IllegalStateException("CSV 行字段数异常（期望 17，实际 " + f.length + "）: " + line);
		}
		return Bar.builder()
				.gatewayId(contract.gatewayId())
				.contract(contract)
				.actionDay(LocalDate.parse(f[0]))
				.actionTime(LocalTime.parse(f[1]))
				.tradingDay(LocalDate.parse(f[2]))
				.actionTimestamp(Long.parseLong(f[3]))
				.openPrice(Double.parseDouble(f[4]))
				.highPrice(Double.parseDouble(f[5]))
				.lowPrice(Double.parseDouble(f[6]))
				.closePrice(Double.parseDouble(f[7]))
				.openInterest(Long.parseLong(f[8]))
				.openInterestDelta(Integer.parseInt(f[9]))
				.volume(Double.parseDouble(f[10]))
				.volumeDelta(Double.parseDouble(f[11]))
				.turnover(Double.parseDouble(f[12]))
				.turnoverDelta(Double.parseDouble(f[13]))
				.preOpenInterest(Long.parseLong(f[14]))
				.preClosePrice(Double.parseDouble(f[15]))
				.preSettlePrice(Double.parseDouble(f[16]))
				.interval(Interval.M1)
				.unstable(false)
				.channelType(ChannelType.PLAYBACK)
				.build();
	}
}
