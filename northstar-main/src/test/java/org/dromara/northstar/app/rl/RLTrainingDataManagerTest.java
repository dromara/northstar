package org.dromara.northstar.app.rl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.dromara.northstar.common.IDataSource;
import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.gateway.IContract;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RLTrainingDataManagerTest {

	private static final String SYMBOL = "rb0000@SHFE@FUTURES";
	private static final String TASK_ID = "task-1";

	@TempDir
	Path dataRoot;

	RLTrainingDataManager manager;
	Contract contract;
	IContract ic;
	IDataSource dataSource;

	@BeforeEach
	void setUp() {
		manager = new RLTrainingDataManager(dataRoot);
		contract = Contract.builder()
				.contractId(SYMBOL + "@INDEX")
				.unifiedSymbol(SYMBOL)
				.symbol("rb0000")
				.name("螺纹钢指数")
				.exchange(xyz.redtorch.pb.CoreEnum.ExchangeEnum.SHFE)
				.productClass(xyz.redtorch.pb.CoreEnum.ProductClassEnum.FUTURES)
				.multiplier(10)
				.priceTick(1.0)
				.channelType(ChannelType.PLAYBACK)
				.build();
		dataSource = mock(IDataSource.class);
		ic = mock(IContract.class);
		when(ic.contract()).thenReturn(contract);
		when(ic.dataSource()).thenReturn(dataSource);
	}

	/** 生成 [from, to] 与 [startDate, dataEnd] 交集内的 M1 bar（3 根/天，降序返回模拟数据源） */
	private List<Bar> barsForRange(LocalDate from, LocalDate to) {
		return barsForRange(from, to, LocalDate.now());
	}

	/** 生成 [from, to] 与 [startDate, dataEnd] 交集内的 M1 bar（3 根/天，降序返回模拟数据源） */
	private List<Bar> barsForRange(LocalDate from, LocalDate to, LocalDate dataEnd) {
		LocalDate startDate = LocalDate.now().minusDays(30);
		List<Bar> bars = new ArrayList<>();
		for (LocalDate day = from; !day.isAfter(to) && !day.isAfter(dataEnd); day = day.plusDays(1)) {
			if (day.isBefore(startDate)) {
				continue;
			}
			for (int i = 0; i < 3; i++) {
				LocalTime time = LocalTime.of(10, 1).plusMinutes(i);
				bars.add(Bar.builder()
						.contract(contract)
						.actionDay(day)
						.actionTime(time)
						.tradingDay(day)
						.actionTimestamp(day.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
						.openPrice(3000 + i).highPrice(3010 + i)
						.lowPrice(2990 + i).closePrice(3005 + i)
						.openInterest(5000 + i).openInterestDelta(i)
						.volume(1000 + i).volumeDelta(10 + i)
						.turnover(1e6 + i).turnoverDelta(1e4 + i)
						.preOpenInterest(4990 + i).preClosePrice(2999 + i).preSettlePrice(2998 + i)
						.interval(Interval.M1)
						.channelType(ChannelType.PLAYBACK)
						.build());
			}
		}
		bars.sort(Comparator.comparingLong(Bar::actionTimestamp).reversed());	// 数据源返回降序
		return bars;
	}

	/** 数据源持续返回到今天的数据，避免正常用例触发提前终止 */
	private void stubBarsThroughToday() {
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(inv -> barsForRange(inv.getArgument(2), inv.getArgument(3)));
	}

	@Test
	void fetchSaveLoadRoundTrip() throws IOException {
		LocalDate startDate = LocalDate.now().minusDays(30);
		stubBarsThroughToday();

		int written = manager.fetchAndSave(ic, startDate, TASK_ID, "test-task");

		int expectedBars = (int) (java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now()) + 1) * 3;
		assertEquals(expectedBars, written, "每天 3 根 bar");
		assertTrue(manager.dataExists(TASK_ID, SYMBOL), "落盘后应判定数据存在");
		assertFalse(Files.exists(dataRoot.resolve(TASK_ID).resolve(SYMBOL + ".tmp")), "临时文件应已原子改名");

		List<Bar> bars = manager.load(TASK_ID, contract);
		assertEquals(written, bars.size());
		assertTrue(bars.stream().allMatch(b -> b.contract().equals(contract)));
		assertTrue(bars.stream().allMatch(b -> b.interval() == Interval.M1));
		assertTrue(bars.stream().allMatch(b -> b.channelType() == ChannelType.PLAYBACK));
		for (int i = 1; i < bars.size(); i++) {
			assertTrue(bars.get(i).actionTimestamp() >= bars.get(i - 1).actionTimestamp(), "读回数据应为时间升序");
		}
		Bar first = bars.get(0);
		assertEquals(startDate, first.actionDay());
		assertEquals(LocalTime.of(10, 1), first.actionTime());
		assertEquals(3000, first.openPrice());
		assertEquals(3010, first.highPrice());
		assertEquals(2990, first.lowPrice());
		assertEquals(3005, first.closePrice());
		assertEquals(5000, first.openInterest());
		assertEquals(1000, first.volume());
		assertEquals(10, first.volumeDelta());
		assertEquals(1e6, first.turnover());
		assertEquals(1e4, first.turnoverDelta());
		assertEquals(4990, first.preOpenInterest());
		assertEquals(2999, first.preClosePrice());
		assertEquals(2998, first.preSettlePrice());
	}

	@Test
	void fetchHandlesImmutablePageFromDataSource() throws IOException {
		LocalDate startDate = LocalDate.now().minusDays(30);
		// 真实数据源返回不可变列表，stub 包装一层模拟
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(inv -> List.copyOf(barsForRange(inv.getArgument(2), inv.getArgument(3))));

		int written = manager.fetchAndSave(ic, startDate, TASK_ID, "test-task");

		int expectedBars = (int) (java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now()) + 1) * 3;
		assertEquals(expectedBars, written);
		assertEquals(expectedBars, manager.load(TASK_ID, contract).size());
	}

	@Test
	void fetchFailsWhenEmptyPagesTruncateRequestedRange() {
		LocalDate startDate = LocalDate.now().minusDays(60);
		LocalDate dataEnd = startDate.plusDays(4);
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(inv -> barsForRange(inv.getArgument(2), inv.getArgument(3), dataEnd));

		assertThrows(IllegalStateException.class,
				() -> manager.fetchAndSave(ic, startDate, TASK_ID, "test-task"));
		assertFalse(manager.dataExists(TASK_ID, SYMBOL), "提前截断的数据不能被标记为完整就绪");
	}

	@Test
	void dataExistsIgnoresTmpFile() throws IOException {
		Path taskDir = dataRoot.resolve(TASK_ID);
		Files.createDirectories(taskDir);
		Files.writeString(taskDir.resolve(SYMBOL + ".tmp"), "半截文件");

		assertFalse(manager.dataExists(TASK_ID, SYMBOL), ".tmp 半截文件不算已加载");
	}

	@Test
	void loadThrowsWhenFileMissing() {
		IllegalStateException e = assertThrows(IllegalStateException.class, () -> manager.load(TASK_ID, contract));
		assertTrue(e.getMessage().contains("数据文件不存在"));
	}

	@Test
	void loadRejectsDataBeyondAssignedQuota() throws IOException {
		LocalDate startDate = LocalDate.now().minusDays(7);
		stubBarsThroughToday();
		manager.fetchAndSave(ic, startDate, TASK_ID, "test-task");

		IllegalStateException e = assertThrows(IllegalStateException.class,
				() -> manager.load(TASK_ID, contract, 1));
		assertTrue(e.getMessage().contains("装载上限"), e.getMessage());
	}

	/* ---------- 跨任务数据复用 ---------- */

	@Test
	void probeRangeReadsFirstAndLastDataLine() throws IOException {
		LocalDate startDate = LocalDate.now().minusDays(30);
		stubBarsThroughToday();
		manager.fetchAndSave(ic, startDate, TASK_ID, "test-task");

		RLTrainingDataManager.CsvRange range = manager.probeRange(TASK_ID, SYMBOL);

		assertNotNull(range);
		assertEquals(startDate, range.firstDay());
		assertEquals(LocalDate.now(), range.lastDay());
		List<Bar> bars = manager.load(TASK_ID, contract);
		assertEquals(bars.get(bars.size() - 1).actionTimestamp(), range.lastTs(), "末行时间戳应取自最后一根 bar");
	}

	@Test
	void probeRangeReturnsNullForMissingOrEmptyFile() throws IOException {
		assertNull(manager.probeRange(TASK_ID, SYMBOL), "文件不存在应返回 null");

		Path taskDir = dataRoot.resolve(TASK_ID);
		Files.createDirectories(taskDir);
		Files.writeString(taskDir.resolve(SYMBOL + ".csv"), "actionDay\n");
		assertNull(manager.probeRange(TASK_ID, SYMBOL), "仅表头的空数据文件应返回 null");
	}

	@Test
	void probeRangeReturnsNullForForeignHeader() throws IOException {
		// 列结构与当前版本不一致的历史文件（跨版本演进）：不可复用
		Path taskDir = dataRoot.resolve(TASK_ID);
		Files.createDirectories(taskDir);
		Files.writeString(taskDir.resolve(SYMBOL + ".csv"), "oldCol1,oldCol2\n2024-01-01,x\n");

		assertNull(manager.probeRange(TASK_ID, SYMBOL));
	}

	@Test
	void reuseFullyCoveredDataCopiesWithoutFetching() throws IOException {
		LocalDate startDate = LocalDate.now().minusDays(10);
		// 旧任务数据一直延续到今天：完整覆盖新任务范围
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(inv -> barsForRange(inv.getArgument(2), inv.getArgument(3), LocalDate.now()));
		manager.fetchAndSave(ic, startDate, "task-old", "old-task");
		RLTrainingDataManager.CsvRange range = manager.probeRange("task-old", SYMBOL);
		assertNotNull(range);
		assertFalse(range.lastDay().isBefore(LocalDate.now()));

		// 复用阶段任何数据源访问都视为失败：完整覆盖必须零拉取
		when(dataSource.getData(any(), any(), any(), any()))
				.thenThrow(new IllegalStateException("完整覆盖时不应再访问数据源"));

		int bars = manager.reuseFrom(TASK_ID, "new-task", ic, startDate, "task-old", range);

		assertEquals(manager.load("task-old", contract).size(), bars, "完整覆盖应为整文件复制");
		assertEquals(bars, manager.load(TASK_ID, contract).size());
	}

	@Test
	void reuseExtendsTailWhenSourceDataEndsBeforeToday() throws IOException {
		LocalDate startDate = LocalDate.now().minusDays(5);
		LocalDate sourceEnd = LocalDate.now().minusDays(3);
		// 旧任务数据止于 sourceEnd（末日早于今天）
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(inv -> barsForRange(inv.getArgument(2), inv.getArgument(3), sourceEnd));
		manager.fetchAndSave(ic, startDate, "task-old", "old-task");
		RLTrainingDataManager.CsvRange range = manager.probeRange("task-old", SYMBOL);
		assertNotNull(range);
		assertEquals(sourceEnd, range.lastDay());

		// 复用时数据源已有更新到今天的数据
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(inv -> barsForRange(inv.getArgument(2), inv.getArgument(3), LocalDate.now()));

		int bars = manager.reuseFrom(TASK_ID, "new-task", ic, startDate, "task-old", range);

		List<Bar> loaded = manager.load(TASK_ID, contract);
		assertEquals(loaded.size(), bars);
		assertEquals(startDate, loaded.get(0).actionDay());
		assertEquals(LocalDate.now(), loaded.get(loaded.size() - 1).actionDay(), "新数据范围更大时应补全到今天");
		long distinctTs = loaded.stream().mapToLong(Bar::actionTimestamp).distinct().count();
		assertEquals(loaded.size(), distinctTs, "拼接 + 补全后不应有重复 bar");
		long expectedDays = java.time.temporal.ChronoUnit.DAYS.between(startDate, LocalDate.now()) + 1;
		assertEquals(expectedDays * 3, loaded.size(), "[startDate, 今天] 每天 3 根 bar");
	}

	@Test
	void reuseTrimsHeadBeforeNewStartDate() throws IOException {
		LocalDate oldStart = LocalDate.now().minusDays(5);
		LocalDate sourceEnd = LocalDate.now().minusDays(3);
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(inv -> barsForRange(inv.getArgument(2), inv.getArgument(3), sourceEnd));
		manager.fetchAndSave(ic, oldStart, "task-old", "old-task");
		RLTrainingDataManager.CsvRange range = manager.probeRange("task-old", SYMBOL);
		assertNotNull(range);

		// 新任务训练起始日更晚：旧数据头部应被裁剪
		LocalDate newStart = oldStart.plusDays(2);
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(inv -> barsForRange(inv.getArgument(2), inv.getArgument(3), LocalDate.now()));

		int bars = manager.reuseFrom(TASK_ID, "new-task", ic, newStart, "task-old", range);

		List<Bar> loaded = manager.load(TASK_ID, contract);
		assertEquals(loaded.size(), bars);
		assertEquals(newStart, loaded.get(0).actionDay(), "早于新训练起始日的旧数据应被裁剪");
		assertEquals(LocalDate.now(), loaded.get(loaded.size() - 1).actionDay());
		long expectedDays = java.time.temporal.ChronoUnit.DAYS.between(newStart, LocalDate.now()) + 1;
		assertEquals(expectedDays * 3, loaded.size());
	}
}
