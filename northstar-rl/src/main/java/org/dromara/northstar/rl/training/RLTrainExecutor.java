package org.dromara.northstar.rl.training;

import java.nio.file.Path;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * 单轮离线训练执行器：唯一的跨语言边界。
 *
 * 生产实现为 {@link PythonTrainExecutor}（子进程无状态，崩溃不拖垮 JVM）；
 * 测试可替换为不落盘 PyTorch 模型的桩实现。
 */
public interface RLTrainExecutor {

	/**
	 * 执行一轮离线训练：读 checkpoint + 经验数据 -> 训练 -> 存 checkpoint -> 导出 model.pt。
	 *
	 * @param modelDir		模型目录（含模型级 metadata.json）
	 * @param version		训练版本号（版本目录 versions/v{version}）
	 * @param gradSteps		本轮梯度更新步数
	 * @param lrOverride	覆盖版本 metadata 中的学习率（轮边界调参；null 表示沿用）
	 * @param seed			随机种子
	 * @param episodeBars	单局最长 bar 数（任务参数；γ 配置为自动时 Python 端据此推导折扣因子）
	 * @return				本轮训练结果
	 */
	RLTrainResult trainRound(Path modelDir, int version, int gradSteps, Double lrOverride, long seed,
			int episodeBars) throws Exception;

	/**
	 * 可中止变体：abortSignal 置位时尽快终止底层训练进程并抛出 {@link InterruptedException}。
	 * 任务被人工停止/删除时，避免分钟级的 Python 子进程成为孤儿继续占用资源。
	 * 默认实现退化为不可中止（桩实现等无进程资源的场景）。
	 */
	default RLTrainResult trainRound(Path modelDir, int version, int gradSteps, Double lrOverride, long seed,
			int episodeBars, BooleanSupplier abortSignal) throws Exception {
		return trainRound(modelDir, version, gradSteps, lrOverride, seed, episodeBars);
	}

	/**
	 * @param loss			本轮平均 loss（Python stdout 结构化输出解析而来）
	 * @param trainedSteps	实际执行的梯度步数
	 * @param bufferSize	训练后经验池大小
	 */
	record RLTrainResult(double loss, int trainedSteps, int bufferSize, int newSamples,
			double effectiveGamma, double lossStdDev, double lossMax, double qMean, double targetQMean,
			double tdErrorMean, double gradNormMean, double gradClippedRatio,
			Map<String, Integer> bufferActionCounts, Map<String, Integer> bufferContractCounts,
			double bufferTerminatedRatio) {

		public RLTrainResult(double loss, int trainedSteps, int bufferSize) {
			this(loss, trainedSteps, bufferSize, 0, Double.NaN, Double.NaN, Double.NaN,
					Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
					Map.of(), Map.of(), Double.NaN);
		}
	}
}
