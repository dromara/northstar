package org.dromara.northstar.rl.training;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import ai.djl.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;

/**
 * Python 单轮离线训练执行器：调用 training/train_round.py 子进程。
 *
 * Python 侧通过 stdout 输出结构化结果（LOSS=... TRAINED_STEPS=... BUFFER_SIZE=...），
 * 本类负责解析；stderr 直通日志。
 */
@Slf4j
public class PythonTrainExecutor implements RLTrainExecutor {

	private final String python;		// Python 解释器路径
	private final Path trainingDir;		// train_round.py 所在目录
	private final long timeoutMinutes;

	public PythonTrainExecutor(String python, Path trainingDir) {
		this(python, trainingDir, 30);
	}

	public PythonTrainExecutor(String python, Path trainingDir, long timeoutMinutes) {
		this.python = python;
		this.trainingDir = trainingDir;
		this.timeoutMinutes = timeoutMinutes;
	}

	@Override
	public RLTrainResult trainRound(Path modelDir, int version, int gradSteps, Double lrOverride, long seed,
			int episodeBars) throws IOException, InterruptedException {
		return trainRound(modelDir, version, gradSteps, lrOverride, seed, episodeBars, () -> false);
	}

	@Override
	public RLTrainResult trainRound(Path modelDir, int version, int gradSteps, Double lrOverride, long seed,
			int episodeBars, BooleanSupplier abortSignal) throws IOException, InterruptedException {
		if (!Files.isRegularFile(trainingDir.resolve("train_round.py"))) {
			throw new IllegalStateException("训练脚本不存在: " + trainingDir.resolve("train_round.py").toAbsolutePath());
		}
		ProcessBuilder pb = new ProcessBuilder(python, "train_round.py",
				"--model-dir", modelDir.toAbsolutePath().toString(),
				"--version", String.valueOf(version),
				"--grad-steps", String.valueOf(gradSteps),
				"--seed", String.valueOf(seed),
				"--episode-bars", String.valueOf(episodeBars));
		if (lrOverride != null) {
			pb.command().addAll(java.util.List.of("--lr", String.valueOf(lrOverride)));
		}
		pb.directory(trainingDir.toFile());
		pb.environment().put("PYTHONUTF8", "1");	// Windows 中文系统默认 GBK，强制 UTF-8
		pb.redirectErrorStream(false);
		Process process = pb.start();
		StringBuilder stderrBuf = new StringBuilder();
		Thread stderrReader = new Thread(() -> {
			try (BufferedReader r = new BufferedReader(
					new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = r.readLine()) != null) {
					stderrBuf.append(line).append('\n');
				}
			} catch (IOException ignore) {
				// 进程结束时流被关闭，忽略
			}
		});
		stderrReader.setDaemon(true);
		stderrReader.start();

		StdoutResult acc = new StdoutResult();
		try (BufferedReader stdout = new BufferedReader(
				new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = stdout.readLine()) != null) {
				log.debug("[train_round] {}", line);
				parseLine(line, acc);
			}
		}
		awaitProcess(process, abortSignal);
		int exit = process.exitValue();
		if (exit != 0) {
			throw new IllegalStateException("Python 训练失败，退出码 " + exit + "，stderr: " + stderrBuf);
		}
		TrainDetails d = acc.details;
		return new RLTrainResult(acc.loss, acc.trainedSteps, acc.bufferSize,
				value(d.newSamples, 0), value(d.effectiveGamma), value(d.lossStdDev), value(d.lossMax),
				value(d.qMean), value(d.targetQMean), value(d.tdErrorMean), value(d.gradNormMean),
				value(d.gradClippedRatio), d.bufferActionCounts == null ? Map.of() : d.bufferActionCounts,
				d.bufferContractCounts == null ? Map.of() : d.bufferContractCounts, value(d.bufferTerminatedRatio));
	}

	/**
	 * 等待子进程退出：轮询窗口内检查中止信号——任务被人工停止/删除时立刻销毁子进程，
	 * 避免分钟级的孤儿 Python 进程在任务删除后继续占用 CPU/内存（甚至写已删除的目录）。
	 */
	private void awaitProcess(Process process, BooleanSupplier abortSignal)
			throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(timeoutMinutes);
		try {
			while (!process.waitFor(5, TimeUnit.SECONDS)) {
				if (abortSignal.getAsBoolean()) {
					process.destroy();
					if (!process.waitFor(10, TimeUnit.SECONDS)) {
						process.destroyForcibly();
						process.waitFor();
					}
					throw new InterruptedException("训练被人工停止，Python 子进程已终止");
				}
				if (System.nanoTime() > deadline) {
					process.destroyForcibly();
					throw new IllegalStateException("Python 训练超时（" + timeoutMinutes + " 分钟）");
				}
			}
		} catch (InterruptedException e) {
			// 等待线程自身被中断时同样不能留下子进程
			if (process.isAlive()) {
				process.destroyForcibly();
			}
			throw e;
		}
	}

	private static double value(Double value) {
		return value == null ? Double.NaN : value;
	}

	private static int value(Integer value, int defaultValue) {
		return value == null ? defaultValue : value;
	}

	static class TrainDetails {
		Integer newSamples;
		Double effectiveGamma;
		Double lossStdDev;
		Double lossMax;
		Double qMean;
		Double targetQMean;
		Double tdErrorMean;
		Double gradNormMean;
		Double gradClippedRatio;
		Map<String, Integer> bufferActionCounts;
		Map<String, Integer> bufferContractCounts;
		Double bufferTerminatedRatio;
	}

	/** stdout 结构化输出的累积解析结果 */
	static class StdoutResult {
		double loss = Double.NaN;
		int trainedSteps;
		int bufferSize;
		TrainDetails details = new TrainDetails();
	}

	/**
	 * 解析一行 stdout 中的 KEY=VALUE token（忽略无关 token 与畸形片段）；
	 * LOSS 取值 "nan" 表示该轮无有效梯度更新（如经验池样本不足），按 NaN 透传。
	 * 数值解析防御性兜底：Python 端混洗日志混入畸形 token（如 LOSS=abc、inf）不应拖垮整轮。
	 */
	static void parseLine(String line, StdoutResult acc) {
		for (String token : line.trim().split("\\s+")) {
			String[] kv = token.split("=", 2);
			if (kv.length != 2) {
				continue;
			}
			switch (kv[0]) {
				case "LOSS" -> acc.loss = parseDoubleOrNan(kv[1]);
				case "TRAINED_STEPS" -> acc.trainedSteps = parseIntOrDefault(kv[1], acc.trainedSteps);
				case "BUFFER_SIZE" -> acc.bufferSize = parseIntOrDefault(kv[1], acc.bufferSize);
				case "TRAIN_METRICS" -> parseTrainMetrics(kv[1], acc);
				default -> { }
			}
		}
	}

	private static double parseDoubleOrNan(String s) {
		if ("nan".equalsIgnoreCase(s)) {
			return Double.NaN;
		}
		if ("inf".equalsIgnoreCase(s)) {
			return Double.POSITIVE_INFINITY;
		}
		if ("-inf".equalsIgnoreCase(s)) {
			return Double.NEGATIVE_INFINITY;
		}
		try {
			return Double.parseDouble(s);
		} catch (NumberFormatException e) {
			return Double.NaN;
		}
	}

	private static int parseIntOrDefault(String s, int defaultValue) {
		try {
			return Integer.parseInt(s);
		} catch (NumberFormatException e) {
			return defaultValue;
		}
	}

	private static void parseTrainMetrics(String json, StdoutResult acc) {
		try {
			TrainDetails details = JsonUtils.GSON.fromJson(json, TrainDetails.class);
			if (details != null) {
				acc.details = details;
			}
		} catch (Exception e) {
			log.warn("TRAIN_METRICS 解析失败，沿用上一轮统计: {}", e.getMessage());
		}
	}
}
