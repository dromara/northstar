package org.dromara.northstar.rl.training;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * PythonTrainExecutor 单测：stdout 结构化 token 解析（parseLine）与前置校验。
 * 不起真实 Python 进程；非零退出码路径依赖子进程行为，不在此覆盖。
 */
class PythonTrainExecutorTest {

    @TempDir
    Path trainingDir;

    @Test
    void parsesStandardResultTokens() {
        PythonTrainExecutor.StdoutResult acc = new PythonTrainExecutor.StdoutResult();
        PythonTrainExecutor.parseLine("LOSS=0.123 TRAINED_STEPS=300 BUFFER_SIZE=5200", acc);

        assertEquals(0.123, acc.loss, 1e-9);
        assertEquals(300, acc.trainedSteps);
        assertEquals(5200, acc.bufferSize);
    }

    @Test
    void parsesNanLoss() {
        PythonTrainExecutor.StdoutResult acc = new PythonTrainExecutor.StdoutResult();
        PythonTrainExecutor.parseLine("LOSS=nan TRAINED_STEPS=0 BUFFER_SIZE=120", acc);

        assertTrue(Double.isNaN(acc.loss), "LOSS=nan 应解析为 NaN（该轮无有效梯度更新）");
        assertEquals(0, acc.trainedSteps);
        assertEquals(120, acc.bufferSize);

        PythonTrainExecutor.parseLine("LOSS=NaN", acc);
        assertTrue(Double.isNaN(acc.loss), "大小写不敏感");
    }

    @Test
    void parsesExtendedTrainingMetrics() {
        PythonTrainExecutor.StdoutResult acc = new PythonTrainExecutor.StdoutResult();
        PythonTrainExecutor.parseLine("TRAIN_METRICS={\"newSamples\":32,\"effectiveGamma\":0.99,"
                + "\"qMean\":1.5,\"bufferActionCounts\":{\"1\":20},\"bufferContractCounts\":{\"0\":32},"
                + "\"bufferTerminatedRatio\":0.25}", acc);

        assertEquals(32, acc.details.newSamples);
        assertEquals(0.99, acc.details.effectiveGamma);
        assertEquals(1.5, acc.details.qMean);
        assertEquals(20, acc.details.bufferActionCounts.get("1"));
        assertEquals(32, acc.details.bufferContractCounts.get("0"));
        assertEquals(0.25, acc.details.bufferTerminatedRatio);
    }

    @Test
    void ignoresUnrelatedTokensAndMalformedFragments() {
        PythonTrainExecutor.StdoutResult acc = new PythonTrainExecutor.StdoutResult();
        PythonTrainExecutor.parseLine("INFO start training", acc);
        PythonTrainExecutor.parseLine("no-equals-token KEY= OTHER=1", acc);
        PythonTrainExecutor.parseLine("", acc);

        assertTrue(Double.isNaN(acc.loss), "无关 token 不影响解析结果");
        assertEquals(0, acc.trainedSteps);
        assertEquals(0, acc.bufferSize);
    }

    @Test
    void lastTokenWinsOnRepeatedKeys() {
        PythonTrainExecutor.StdoutResult acc = new PythonTrainExecutor.StdoutResult();
        PythonTrainExecutor.parseLine("LOSS=0.5", acc);
        PythonTrainExecutor.parseLine("LOSS=0.25", acc);

        assertEquals(0.25, acc.loss, 1e-9, "同一 key 重复输出时以最后一行为准");
    }

    @Test
    void toleratesMalformedNumericTokens() {
        PythonTrainExecutor.StdoutResult acc = new PythonTrainExecutor.StdoutResult();
        PythonTrainExecutor.parseLine("LOSS=abc TRAINED_STEPS=x BUFFER_SIZE=?", acc);

        assertTrue(Double.isNaN(acc.loss), "畸形 LOSS 应兜底为 NaN 而不是抛异常");
        assertEquals(0, acc.trainedSteps);
        assertEquals(0, acc.bufferSize);

        PythonTrainExecutor.parseLine("LOSS=inf", acc);
        assertEquals(Double.POSITIVE_INFINITY, acc.loss, "Python 端 inf 输出应映射为 +Infinity（下游转 null）");
        PythonTrainExecutor.parseLine("LOSS=-inf", acc);
        assertEquals(Double.NEGATIVE_INFINITY, acc.loss);
    }

    @Test
    void toleratesMalformedTrainMetrics() {
        PythonTrainExecutor.StdoutResult acc = new PythonTrainExecutor.StdoutResult();
        PythonTrainExecutor.parseLine("TRAIN_METRICS={broken-json", acc);

        assertNull(acc.details.newSamples, "畸形 TRAIN_METRICS 不应拖垮整轮解析");
    }

    @Test
    void trainRoundRejectsMissingScript() {
        PythonTrainExecutor executor = new PythonTrainExecutor("python", trainingDir);

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> executor.trainRound(Path.of("models/m"), 1, 300, null, 42, 100));
        assertTrue(e.getMessage().contains("训练脚本不存在"), e.getMessage());
    }
}
