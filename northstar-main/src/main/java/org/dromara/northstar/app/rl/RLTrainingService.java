package org.dromara.northstar.app.rl;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.stream.Stream;

import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.DateTimeConstant;
import org.dromara.northstar.common.constant.FieldType;
import org.dromara.northstar.common.model.ComponentField;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.rl.RLAnalysisFeedback;
import org.dromara.northstar.common.model.rl.RLDataSnapshot;
import org.dromara.northstar.common.model.rl.RLModelVO;
import org.dromara.northstar.common.model.rl.RLParameterChange;
import org.dromara.northstar.common.model.rl.RLRobustnessMetrics;
import org.dromara.northstar.common.model.rl.RLRoundMetrics;
import org.dromara.northstar.common.model.rl.RLStrategyVO;
import org.dromara.northstar.common.model.rl.RLTrainingStatus;
import org.dromara.northstar.common.model.rl.RLTrainingTaskDTO;
import org.dromara.northstar.common.model.rl.RLTrainingTaskDetailVO;
import org.dromara.northstar.common.model.rl.RLTrainingTaskVO;
import org.dromara.northstar.data.jdbc.RLTrainingTaskRepository;
import org.dromara.northstar.data.jdbc.entity.RLTrainingTaskDO;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.dromara.northstar.rl.agent.RLAgent;
import org.dromara.northstar.rl.model.RLModelMetadata;
import org.dromara.northstar.rl.model.RLModelStore;
import org.dromara.northstar.rl.model.RLVersionMetadata;
import org.dromara.northstar.rl.training.RLAlgorithms;
import org.dromara.northstar.rl.training.RLTrainExecutor;
import org.dromara.northstar.strategy.StrategicComponent;
import org.dromara.northstar.strategy.rl.PreprocessType;
import org.dromara.northstar.strategy.rl.RLAlgo;
import org.dromara.northstar.strategy.rl.RLStrategy;
import org.dromara.northstar.support.utils.EventEmitterHolder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.alibaba.fastjson2.JSON;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * RL 训练服务：任务生命周期管理（创建/加载数据/启动训练/查询/调参/暂停/继续/停止）+ 模型与策略目录服务。
 *
 * 任务模式参照 StrategyExplorerService：内存 runner 注册表 + JPA 持久化 + 启动恢复。
 * 生命周期三段式：创建（CREATED）→ 数据加载（LOADING→READY，行情落地 CSV，已存在则跳过）
 * → 启动训练（RUNNING，Runner 只读 CSV，全程零数据源 I/O）。
 * 训练进度的每轮指标通过 SSE（事件名 RL_TRAINING）推送前端。
 */
@Slf4j
@Service
public class RLTrainingService implements CommandLineRunner {

	/** SSE 事件名 */
	public static final String SSE_EVENT = "RL_TRAINING";

	/** 护栏：单合约/全任务装载 bar 数上限（M1 全量驻留内存，超出快速失败防 OOM） */
	static final int MAX_BARS_PER_CONTRACT = 1_500_000;
	static final int MAX_BARS_TOTAL = 3_000_000;

	@Autowired
	RLTrainingTaskRepository repo;
	@Autowired
	ApplicationContext appCtx;
	@Autowired
	MarketCenter mktCenter;
	@Autowired
	EventEmitterHolder emitterHolder;
	@Autowired
	RLModelStore modelStore;
	@Autowired
	RLTrainExecutor trainExecutor;
	@Autowired
	RLTrainingDataManager dataManager;

	/** 多任务串行队列（v1 不做并发训练资源仲裁） */
	private final Semaphore trainLock = new Semaphore(1);
	private final Map<String, RLTrainingRunner> runnerMap = new ConcurrentHashMap<>();
	private final Map<String, Object> taskPersistenceLocks = new ConcurrentHashMap<>();
	/** 数据加载取消标记：删除 LOADING 任务时置位，异步加载循环在合约边界消费并自清残留文件 */
	private final Set<String> loadCancelRequests = ConcurrentHashMap.newKeySet();
	/**
	 * 数据加载专用线程池：分钟级阻塞 I/O，绝不能用 commonPool
	 * （行情事件分发的并行流依赖 commonPool，长任务占满会拖垮全平台行情分发）
	 */
	private final ExecutorService ioExecutor = Executors.newVirtualThreadPerTaskExecutor();

	@PreDestroy
	void shutdown() {
		ioExecutor.shutdown();
	}

	/* ---------------- 目录服务 ---------------- */

	/** RL 策略列表（仅 RLStrategy 实现类） */
	public List<RLStrategyVO> rlStrategies() {
		return appCtx.getBeansWithAnnotation(StrategicComponent.class).values().stream()
				.filter(RLStrategy.class::isInstance)
				.map(bean -> {
					StrategicComponent anno = bean.getClass().getAnnotation(StrategicComponent.class);
					return RLStrategyVO.builder()
							.name(anno.value())
							.className(bean.getClass().getName())
							.build();
				})
				.toList();
	}

	/** 模型列表（含 hyperParamFields、versionDetails、network） */
	public List<RLModelVO> models() {
		return modelStore.listModels().stream()
				.map(meta -> RLModelVO.builder()
						.modelId(modelIdOf(meta))
						.name(meta.getName())
						.algo(meta.getAlgo())
						.strategyClass(meta.getStrategyClass() == null ? "" : meta.getStrategyClass())
						.network(latestVersionNetwork(modelIdOf(meta), meta.getLatestVersion()))
						.hyperParamFields(new ArrayList<>(RLAlgorithms.hyperParamsOf(meta.getAlgo()).getMetaInfo()))
						.versionDetails(modelStore.listVersions(modelIdOf(meta)).stream()
								.map(v -> RLModelVO.VersionMetaVO.builder()
										.version(v.getVersion())
										.hyperParams(v.getTraining().getHyperParams())
										.build())
								.toList())
						.latestVersion(meta.getLatestVersion())
						.build())
				.toList();
	}

	/**
	 * 模型网络结构：读取最新版本的版本级 metadata 中 Python 回写的 network 字段（不透明透传）。
	 * 无已训练版本或 Python 尚未回写时为 null。
	 */
	private RLModelVO.NetworkVO latestVersionNetwork(String modelId, int latestVersion) {
		if (latestVersion <= 0) {
			return null;
		}
		return modelStore.findVersion(modelId, latestVersion)
				.map(RLVersionMetadata::getNetwork)
				.filter(Objects::nonNull)
				.map(network -> {
					Object hidden = network.get("hidden");
					List<Integer> hiddenLayers = hidden instanceof List<?> list
							? list.stream().map(n -> ((Number) n).intValue()).toList()
							: null;
					return RLModelVO.NetworkVO.builder()
							.hidden(hiddenLayers)
							.activation(network.get("activation") instanceof String s ? s : null)
							.build();
				})
				.orElse(null);
	}

	/* ---------------- 任务生命周期 ---------------- */

	public synchronized RLTrainingTaskVO createTask(RLTrainingTaskDTO dto) {
		Assert.hasText(dto.getStrategyClass(), "策略不能为空");
		Assert.hasText(dto.getModelId(), "模型不能为空");
		Assert.isTrue(dto.getModelId().matches("[\\w\\-.]+") && !dto.getModelId().matches("\\.{1,2}"),
				"模型 ID 含非法字符（仅允许字母数字、下划线、中划线、点，且不能为 . 或 ..）");
		Assert.notEmpty(dto.getContracts(), "合约不能为空");
		Assert.isTrue(dto.getTotalRounds() > 0, "总轮数必须为正数");
		Assert.isTrue(dto.getEpisodesPerRound() > 0, "每轮局数必须为正数");
		Assert.notNull(dto.getInitBalance(), "沙箱初始资金不能为空");
		Assert.isTrue(dto.getInitBalance() > 0, "沙箱初始资金必须为正数");
		Assert.notNull(dto.getMaxHoldingBars(), "决策点超时强触发 bar 数不能为空");
		Assert.isTrue(dto.getMaxHoldingBars() >= 1, "决策点超时强触发 bar 数至少为 1");
		Assert.notNull(dto.getRuinThreshold(), "权益击穿阈值不能为空");
		Assert.isTrue(dto.getRuinThreshold() > 0 && dto.getRuinThreshold() < 1,
				"权益击穿阈值必须在 (0, 1) 区间内");
		Assert.notNull(dto.getMaxEpisodeDays(), "单局最长天数不能为空");
		Assert.isTrue(dto.getMaxEpisodeDays() >= 1, "单局最长天数至少为 1");
		Assert.notNull(dto.getDefaultVolume(), "默认开仓数量不能为空");
		Assert.isTrue(dto.getDefaultVolume() > 0, "默认开仓数量必须大于 0");

		// 两个起始日期严格递增：数据范围 = [训练起始日, 数据末日]，训练=[训练起始, 验证起始)、验证=[验证起始, 数据末日]
		LocalDate trainStart = LocalDate.parse(dto.getTrainStartDate(), DateTimeConstant.D_FORMAT_FORMATTER);
		LocalDate validationStart = LocalDate.parse(dto.getValidationStartDate(), DateTimeConstant.D_FORMAT_FORMATTER);
		Assert.isTrue(trainStart.isBefore(validationStart),
				"训练/验证起始日必须严格递增");
		if (dto.getTestStartDate() != null && !dto.getTestStartDate().isBlank()) {
			LocalDate testStart = LocalDate.parse(dto.getTestStartDate(), DateTimeConstant.D_FORMAT_FORMATTER);
			Assert.isTrue(validationStart.isBefore(testStart), "验证/独立测试起始日必须严格递增");
		}
		if (dto.getMaxAcceptableDrawdown() != null) {
			Assert.isTrue(dto.getMaxAcceptableDrawdown() > 0 && dto.getMaxAcceptableDrawdown() <= 100,
					"最大可接受回撤必须在 (0, 100] 之间");
		}
		if (dto.getMinEvalTrades() != null) {
			Assert.isTrue(dto.getMinEvalTrades() > 0, "最低评估交易数必须为正数");
		}
		if (dto.getMaxFeeToProfitRatio() != null) {
			Assert.isTrue(dto.getMaxFeeToProfitRatio() >= 0, "手续费占利润上限不能为负数");
		}

		RLStrategy strategy = findRLStrategy(dto.getStrategyClass());
		if (!dto.getModelId().equals(strategy.modelName())) {
			throw new IllegalArgumentException(String.format(
					"模型与策略不匹配：策略 %s 绑定的模型名为 %s，与请求模型 %s 不一致",
					dto.getStrategyClass(), strategy.modelName(), dto.getModelId()));
		}
		// 模型级 metadata 是可重建的传输载荷：缺失/陈旧一律由策略现场 spec 引导重建（syncModel），
		// 不再要求 metadata 预置，也不因 metadata 缺失/陈旧而失败
		RLModelMetadata model = modelStore.syncModel(strategy);
		Assert.isTrue(dto.getStrategyClass().equals(model.getStrategyClass()),
				"模型与策略不匹配：模型绑定 " + model.getStrategyClass());
		// 训练侧（Python registry）与推理侧（RLAgent）v1 仅实现 DQN，创建期拦截避免训练第一轮才失败
		Assert.isTrue(model.getAlgo() == RLAlgo.DQN, "当前版本仅支持 DQN 算法（PPO 将在后续版本提供）");

		// 超参数：字段清单来自模型的 Hyperparameter 定义，值 = 默认值 + 表单覆盖
		Map<String, Double> hyperParams = RLAlgorithms.hyperParamDefaults(model.getAlgo());
		if (dto.getHyperParams() != null) {
			dto.getHyperParams().forEach((k, v) -> {
				if (!hyperParams.containsKey(k)) {
					throw new IllegalArgumentException("模型 " + model.getAlgo() + " 不支持超参数: " + k);
				}
				hyperParams.put(k, v);
			});
		}
		validateHyperParams(model.getAlgo(), hyperParams);
		String taskId = UUID.randomUUID().toString();

		// fork 新版本（双重校验 + 权重继承 / 显式降级）
		// 采样种子限定在 [0, 2^32-1]：Python 端 numpy 播种只允许该范围，超出会直接报错
		long seed = UUID.randomUUID().getLeastSignificantBits() & 0xFFFFFFFFL;
		RLVersionMetadata.TrainingInfo training = new RLVersionMetadata.TrainingInfo();
		training.setRounds(dto.getTotalRounds());
		training.setTrainStartDate(dto.getTrainStartDate());
		training.setValidationStartDate(dto.getValidationStartDate());
		training.setContracts(dto.getContracts());
		training.setSeed(seed);
		training.setSourceTaskId(taskId);
		training.setStrategySemanticVersion(strategy.semanticVersion());
		// 触发条件摘要：影响转移语义但不进 specHash，记入版本 metadata 供复盘
		training.setTriggerSummary(String.format("策略=%s, 决策点超时强触发=%dbar, 权益击穿阈值=%s, 单局最长=%d天",
				dto.getStrategyClass(), dto.getMaxHoldingBars(), dto.getRuinThreshold(), dto.getMaxEpisodeDays()));
		boolean inheritWeights = dto.getInheritWeights() != null ? dto.getInheritWeights() : dto.getBaseVersion() > 0;
		RLVersionMetadata version = modelStore.forkVersion(
				strategy, dto.getBaseVersion(), inheritWeights, hyperParams, training);

		RLTrainingTaskRecord record = RLTrainingTaskRecord.builder()
				.taskId(taskId)
				.strategyClass(dto.getStrategyClass())
				.strategyName(strategy.name())
				.modelId(dto.getModelId())
				.modelName(model.getName())
				.algo(model.getAlgo())
				.baseVersion(dto.getBaseVersion())
				.targetVersion(version.getVersion())
				.contracts(dto.getContracts())
				.trainStartDate(dto.getTrainStartDate())
				.validationStartDate(dto.getValidationStartDate())
				.totalRounds(dto.getTotalRounds())
				.episodesPerRound(dto.getEpisodesPerRound())
				.initBalance(dto.getInitBalance())
				.maxHoldingBars(dto.getMaxHoldingBars())
				.ruinThreshold(dto.getRuinThreshold())
				.maxEpisodeDays(dto.getMaxEpisodeDays())
				.defaultVolume(dto.getDefaultVolume())
				.hyperParams(hyperParams)
				.status(RLTrainingStatus.CREATED)
				.currentRound(0)
				.createdAt(System.currentTimeMillis())
				.seed(seed)
				.metrics(new ArrayList<>())
				.testStartDate(dto.getTestStartDate())
				.optimizationObjective(Objects.toString(dto.getOptimizationObjective(), "RETURN"))
				.maxAcceptableDrawdown(dto.getMaxAcceptableDrawdown())
				.minEvalTrades(dto.getMinEvalTrades())
				.maxFeeToProfitRatio(dto.getMaxFeeToProfitRatio())
				.experimentNote(dto.getExperimentNote())
				.strategySemanticVersion(strategy.semanticVersion())
				.dataSnapshots(new ArrayList<>())
				.parameterChanges(new ArrayList<>())
				.analysisFeedback(new ArrayList<>())
					.analysisHistory(new ArrayList<>())
					.analysisMessages(new ArrayList<>())
				.build();
		try {
			// 创建只做参数校验与版本 fork，不加载数据、不启动训练；落库失败回收 fork 的版本
			persist(record);
			return toVO(record);
		} catch (Exception e) {
			// 创建失败：回收刚 fork 的版本目录并回退 latest_version，不留半提交状态；
			// 回收失败不掩盖原始失败，作为 suppressed 附加到原异常，便于排查版本目录泄漏
			try {
				recycleForkedVersion(dto.getModelId(), version.getVersion());
			} catch (Exception rollbackEx) {
				log.warn("回滚模型 {} 版本 v{} 失败: {}", dto.getModelId(), version.getVersion(), rollbackEx.getMessage());
				e.addSuppressed(rollbackEx);
			}
			throw e instanceof RuntimeException re
					? re
					: new IllegalStateException("训练任务创建失败：" + e.getMessage(), e);
		}
	}

	/**
	 * 异步加载训练数据：逐合约落地 CSV；已存在的合约文件直接跳过（断点续传）；
	 * 否则优先复用同模型历史任务已落盘的数据（旧数据覆盖起点但末日偏旧时仅补全尾部）。
	 * 全部就绪后任务进入 READY；任一合约失败回到 CREATED 并记录原因，可重试。
	 */
	public synchronized RLTrainingTaskVO loadData(String taskId) {
		RLTrainingTaskRecord record = findRecord(taskId);
		Assert.isTrue(record.getStatus() == RLTrainingStatus.CREATED, "仅待加载状态的任务可以加载数据");
		record.setStatus(RLTrainingStatus.LOADING);
		record.setFailReason(null);
		record.setDataLoadedContracts(0);
		record.setDataLoadedBars(0);
		record.setDataCurrentContract(null);
		persist(record);
		notify(record);
		CompletableFuture.runAsync(() -> doLoadData(record), ioExecutor);
		return toVO(record);
	}

	private void doLoadData(RLTrainingTaskRecord record) {
		try {
			// 数据直接从训练起始日开始加载：episode 开局预热由策略 isWarmupCompleted 自报，
			// 不再预留独立预热数据窗口
			LocalDate dataStart = LocalDate.parse(record.getTrainStartDate(), DateTimeConstant.D_FORMAT_FORMATTER);
			// 同模型历史任务按创建时间倒序（就近优先），逐个对比匹配可复用的已落盘数据
			List<RLTrainingTaskRecord> candidates = reusableDataCandidates(record);
			for (String unifiedSymbol : record.getContracts()) {
				if (loadCancelled(record)) {
					return;
				}
				record.setDataCurrentContract(unifiedSymbol);
				if (dataManager.dataExists(record.getTaskId(), unifiedSymbol)) {
					log.info("RL 任务 {} 合约 {} 数据文件已存在，跳过加载", record.displayName(), unifiedSymbol);
				} else {
					IContract ic = mktCenter.getContract(ChannelType.PLAYBACK, unifiedSymbol);
					ReuseMatch reuse = findBestReuse(candidates, unifiedSymbol, dataStart);
					int bars = reuse != null
							? dataManager.reuseFrom(record.getTaskId(), record.displayName(), ic, dataStart,
									reuse.taskId(), reuse.range())
							: dataManager.fetchAndSave(ic, dataStart, record.getTaskId(), record.displayName());
					record.setDataLoadedBars(record.getDataLoadedBars() + bars);
				}
				record.setDataLoadedContracts(record.getDataLoadedContracts() + 1);
				persistQuietly(record);
				notify(record);
			}
			if (loadCancelled(record)) {
				return;
			}
			record.setStatus(RLTrainingStatus.READY);
			record.setDataCurrentContract(null);
		} catch (Exception e) {
			log.error("RL 任务 {} 数据加载失败", record.displayName(), e);
			record.setStatus(RLTrainingStatus.CREATED);
			record.setFailReason("数据加载失败：" + e.getMessage());
		}
		persistQuietly(record);
		notify(record);
	}

	/**
	 * 可复用数据候选：同模型的历史任务（排除自身），按创建时间倒序排列。
	 * 数据是否真实可复用由 findBestReuse 按合约逐个探测 CSV 区间确认。
	 */
	private List<RLTrainingTaskRecord> reusableDataCandidates(RLTrainingTaskRecord record) {
		List<RLTrainingTaskRecord> candidates = new ArrayList<>();
		repo.findAll().forEach(doObj -> {
			RLTrainingTaskRecord other = doObj.convertTo();
			if (!other.getTaskId().equals(record.getTaskId()) && other.getModelId().equals(record.getModelId())) {
				candidates.add(other);
			}
		});
		candidates.sort(Comparator.comparingLong(RLTrainingTaskRecord::getCreatedAt).reversed());
		return candidates;
	}

	/**
	 * 逐个对比候选任务已落盘的合约数据，返回可复用程度最高（数据末日最新、需补全的尾部最短）的匹配。
	 * 匹配条件：旧数据首日不晚于本任务训练起始日（旧数据范围覆盖本任务起点，缺尾可补全）。
	 * 无匹配时返回 null，调用方回退为全量拉取。
	 */
	private ReuseMatch findBestReuse(List<RLTrainingTaskRecord> candidates, String unifiedSymbol, LocalDate startDate) {
		ReuseMatch best = null;
		for (RLTrainingTaskRecord candidate : candidates) {
			try {
				if (!dataManager.dataExists(candidate.getTaskId(), unifiedSymbol)) {
					continue;
				}
				RLTrainingDataManager.CsvRange range = dataManager.probeRange(candidate.getTaskId(), unifiedSymbol);
				if (range == null || range.firstDay().isAfter(startDate)) {
					continue;
				}
				if (best == null || range.lastDay().isAfter(best.range().lastDay())) {
					best = new ReuseMatch(candidate.getTaskId(), range);
				}
			} catch (Exception e) {
				log.warn("RL 任务数据复用探测失败（任务 {} 合约 {}），跳过该候选: {}",
						candidate.getTaskId(), unifiedSymbol, e.getMessage());
			}
		}
		return best;
	}

	/** 数据复用匹配结果：源任务 ID 与其 CSV 数据区间 */
	private record ReuseMatch(String taskId, RLTrainingDataManager.CsvRange range) {
	}

	/**
	 * 加载是否已被取消（任务在 LOADING 期间被删除）：消费取消标记并自清残留文件——
	 * 删除方清理数据目录后，加载循环可能又写入新文件，此处兜底再清一次，随后安静退出不落库。
	 */
	private boolean loadCancelled(RLTrainingTaskRecord record) {
		String taskId = record.getTaskId();
		boolean cancelled = loadCancelRequests.remove(taskId);
		if (cancelled || !repo.existsById(taskId)) {
			log.info("RL 任务 {} 数据加载被取消（任务已删除），清理残留文件后退出", record.displayName());
			try {
				dataManager.deleteTaskData(taskId, record.displayName());
			} catch (Exception e) {
				log.warn("清理已删除 RL 任务 {} 的残留数据失败: {}", record.displayName(), e.getMessage());
			}
			return true;
		}
		return false;
	}

	/**
	 * 启动训练：同步构建 Runner（读 CSV + 预热/时段静态校验），校验失败任务置 FAILED 并透出原因。
	 */
	public synchronized RLTrainingTaskVO start(String taskId) {
		RLTrainingTaskRecord record = findRecord(taskId);
		Assert.isTrue(record.getStatus() == RLTrainingStatus.READY, "仅数据就绪的任务可以开始训练");
		try {
			RLTrainingRunner runner = buildRunner(record);
			runnerMap.put(record.getTaskId(), runner);
			record.setStatus(RLTrainingStatus.RUNNING);
			persist(record);
			notify(record);
			runner.startAsync();
			return toVO(record);
		} catch (Exception e) {
			record.setStatus(RLTrainingStatus.FAILED);
			record.setFailReason(e.getMessage());
			persistQuietly(record);
			notify(record);
			throw e instanceof RuntimeException re
					? re
					: new IllegalStateException("训练启动失败：" + e.getMessage(), e);
		}
	}

	public List<RLTrainingTaskVO> listTasks() {
		List<RLTrainingTaskRecord> records = new ArrayList<>();
		repo.findAll().forEach(doObj -> records.add(doObj.convertTo()));
		return records.stream()
				.sorted(Comparator.comparingLong(RLTrainingTaskRecord::getCreatedAt).reversed())
				.map(this::toVO)
				.toList();
	}

	public RLTrainingTaskDetailVO detail(String taskId) {
		RLTrainingTaskRecord record = findRecord(taskId);
		List<String> comparisonNotes = parentComparisonNotes(record);
		int latestRound = record.getMetrics() == null || record.getMetrics().isEmpty() ? 0
				: record.getMetrics().get(record.getMetrics().size() - 1).getRound();
		if (record.getAiAnalysis() != null) {
			record.getAiAnalysis().setStale(latestRound > record.getAiAnalysis().getBasedOnRound());
		}
		if (record.getAnalysisHistory() != null) {
			record.getAnalysisHistory().forEach(report -> report.setStale(latestRound > report.getBasedOnRound()));
		}
		return RLTrainingTaskDetailVO.builder()
				.task(toVO(record))
				.metrics(record.getMetrics())
				.evalInterval(RLTrainingRunner.EVAL_INTERVAL)
				.dataSnapshots(record.getDataSnapshots() == null ? List.of() : record.getDataSnapshots())
				.parameterChanges(record.getParameterChanges() == null ? List.of() : record.getParameterChanges())
				.analysisFeedback(record.getAnalysisFeedback() == null ? List.of() : record.getAnalysisFeedback())
				.parentMetrics(parentMetrics(record))
				.parentComparable(record.getBaseVersion() > 0 && comparisonNotes.isEmpty())
				.parentComparisonNotes(comparisonNotes)
				.robustness(robustness(record))
				.aiAnalysis(record.getAiAnalysis())
				.analysisHistory(record.getAnalysisHistory() == null ? List.of() : record.getAnalysisHistory())
				.analysisMessages(record.getAnalysisMessages() == null ? List.of() : record.getAnalysisMessages())
				.build();
	}

	/** 动态调整超参数（下一轮生效）；FINISHED 任务拒绝调整，FAILED 任务可在修复问题后重试前调整 */
	public synchronized RLTrainingTaskVO updateParams(String taskId, Map<String, Double> params) {
		RLTrainingTaskRecord record = findRecord(taskId);
		Assert.isTrue(record.getStatus() != RLTrainingStatus.FINISHED, "已完结的任务不可调整超参数");
		Assert.notEmpty(params, "超参数不能为空");
		RLModelMetadata model = modelStore.syncModel(findRLStrategy(record.getStrategyClass()));
		Map<String, Double> defaults = RLAlgorithms.hyperParamDefaults(model.getAlgo());
		Map<String, Double> merged = new HashMap<>(record.getHyperParams());
		params.forEach((k, v) -> {
			if (!defaults.containsKey(k)) {
				throw new IllegalArgumentException("模型 " + model.getAlgo() + " 不支持超参数: " + k);
			}
			if (v == null || !Double.isFinite(v)) {
				throw new IllegalArgumentException("超参数 " + k + " 取值非法（须为有限数值）: " + v);
			}
			merged.put(k, v);
		});
		validateHyperParams(model.getAlgo(), merged);
		Map<String, Double> oldValues = new HashMap<>();
		Map<String, Double> newValues = new HashMap<>();
		params.forEach((key, value) -> {
			if (!Objects.equals(record.getHyperParams().get(key), value)) {
				oldValues.put(key, record.getHyperParams().get(key));
				newValues.put(key, value);
			}
		});
		if (!newValues.isEmpty()) {
			if (record.getParameterChanges() == null) {
				record.setParameterChanges(new ArrayList<>());
			}
			record.getParameterChanges().add(RLParameterChange.builder()
					.effectiveRound(record.getCurrentRound() + 1).changedAt(System.currentTimeMillis())
					.source("MANUAL").oldValues(oldValues).newValues(newValues).build());
		}
		record.setHyperParams(merged);
		persist(record);
		return toVO(record);
	}

	public void updateAnalysisState(String taskId, java.util.function.Consumer<RLTrainingTaskRecord> updater) {
		synchronized (taskPersistenceLocks.computeIfAbsent(taskId, _ -> new Object())) {
			RLTrainingTaskRecord latest = findRecord(taskId);
			updater.accept(latest);
			repo.save(RLTrainingTaskDO.convertFrom(latest));
		}
	}

	public synchronized RLTrainingTaskDetailVO addFeedback(String taskId, RLAnalysisFeedback feedback) {
		Assert.hasText(feedback.getSuggestion(), "建议内容不能为空");
		RLTrainingTaskRecord record = findRecord(taskId);
		if (record.getAnalysisFeedback() == null) {
			record.setAnalysisFeedback(new ArrayList<>());
		}
		feedback.setFeedbackId(UUID.randomUUID().toString());
		feedback.setDecision("PENDING");
		feedback.setCreatedAt(System.currentTimeMillis());
		record.getAnalysisFeedback().add(feedback);
		persist(record);
		return detail(taskId);
	}

	public synchronized RLTrainingTaskDetailVO updateFeedback(String taskId, String feedbackId,
			RLAnalysisFeedback feedback) {
		RLTrainingTaskRecord record = findRecord(taskId);
		RLAnalysisFeedback existing = record.getAnalysisFeedback() == null ? null : record.getAnalysisFeedback().stream()
				.filter(f -> feedbackId.equals(f.getFeedbackId())).findFirst().orElse(null);
		Assert.notNull(existing, "反馈记录不存在");
		if (feedback.getDecision() != null) {
			Assert.isTrue(Set.of("PENDING", "ACCEPTED", "REJECTED", "MODIFIED").contains(feedback.getDecision()),
					"反馈决策非法");
			existing.setDecision(feedback.getDecision());
		}
		existing.setActualValue(feedback.getActualValue());
		existing.setEffectiveRound(feedback.getEffectiveRound());
		existing.setOutcome(feedback.getOutcome());
		existing.setEvaluatedAt(System.currentTimeMillis());
		persist(record);
		return detail(taskId);
	}

	public RLTrainingTaskVO pause(String taskId) {
		RLTrainingRunner runner = runnerMap.get(taskId);
		RLTrainingTaskRecord record = findRecord(taskId);
		Assert.isTrue(record.getStatus() == RLTrainingStatus.RUNNING, "仅运行中的任务可以暂停");
		if (runner != null) {
			runner.pause();
		}
		record.setStatus(RLTrainingStatus.PAUSED);
		persist(record);
		notify(record);
		return toVO(record);
	}

	public synchronized RLTrainingTaskVO resume(String taskId) {
		RLTrainingTaskRecord record = findRecord(taskId);
		Assert.isTrue(record.getStatus() == RLTrainingStatus.PAUSED, "仅已暂停的任务可以继续");
		RLTrainingRunner runner = runnerMap.computeIfAbsent(taskId, _ -> {
			try {
				// 服务重启后 runner 不在内存：同步重建训练环境后继续（checkpoint 与经验分片均持久化在版本目录）；
				// 重建失败直接抛给前端，任务保持暂停状态
				RLTrainingRunner rebuilt = buildRunner(record);
				rebuilt.startAsync();
				return rebuilt;
			} catch (Exception e) {
				throw new IllegalStateException("训练环境重建失败：" + e.getMessage(), e);
			}
		});
		record.setStatus(RLTrainingStatus.RUNNING);
		runner.resume();
		persist(record);
		notify(record);
		return toVO(record);
	}

	/**
	 * 重试失败任务：清理失败轮的经验分片（含 ingested 清单回滚）后从当前轮断点续训。
	 *
	 * checkpoint/buffer 由 Python 侧原子写保证一致，失败轮不会产生半提交的训练状态；
	 * 分片回滚后重采样该轮，采样序列由 (seed, round) 确定，重试可复现。
	 * 若失败前 buffer 已持久化该轮样本（buffer 已存但 ingested 未更新的崩溃窗口），
	 * 重试后该轮样本会重复入库一次——与进程崩溃的 at-least-once 语义一致，不影响正确性。
	 */
	public synchronized RLTrainingTaskVO retry(String taskId) {
		RLTrainingTaskRecord record = findRecord(taskId);
		Assert.isTrue(record.getStatus() == RLTrainingStatus.FAILED, "仅失败的任务可以重试");
		discardFailedRoundShards(record);
		try {
			RLTrainingRunner runner = buildRunner(record);
			runnerMap.put(record.getTaskId(), runner);
			record.setStatus(RLTrainingStatus.RUNNING);
			record.setFailReason(null);
			persist(record);
			notify(record);
			runner.startAsync();
			return toVO(record);
		} catch (Exception e) {
			record.setStatus(RLTrainingStatus.FAILED);
			record.setFailReason(e.getMessage());
			persistQuietly(record);
			notify(record);
			throw e instanceof RuntimeException re
					? re
					: new IllegalStateException("训练重试启动失败：" + e.getMessage(), e);
		}
	}

	/**
	 * 丢弃失败轮（currentRound）的全部经验分片，并把对应文件名从 ingested.json 移除，
	 * 使重试重采样该轮时新分片可被 Python 增量读取（分片文件名按 轮次×合约 命名，不清理会被
	 * ExperienceStore 的 APPEND 语义追加重复行、且已 ingested 的旧文件名会遮蔽新分片）。
	 */
	private void discardFailedRoundShards(RLTrainingTaskRecord record) {
		Path roundsDir = modelStore.roundsDir(record.getModelId(), record.getTargetVersion());
		if (!Files.isDirectory(roundsDir)) {
			return;
		}
		String shardPrefix = "replay-r%d-c".formatted(record.getCurrentRound());
		List<String> discarded = new ArrayList<>();
		try (Stream<Path> stream = Files.list(roundsDir)) {
			for (Path shard : stream.filter(p -> p.getFileName().toString().startsWith(shardPrefix)).toList()) {
				Files.deleteIfExists(shard);
				discarded.add(shard.getFileName().toString());
			}
		} catch (IOException e) {
			throw new UncheckedIOException("清理失败轮经验分片失败: " + roundsDir, e);
		}
		if (discarded.isEmpty()) {
			return;
		}
		Path ingestedFile = modelStore.versionDir(record.getModelId(), record.getTargetVersion()).resolve("ingested.json");
		if (!Files.exists(ingestedFile)) {
			return;
		}
		try {
			List<String> ingested = new ArrayList<>(JSON.parseArray(Files.readString(ingestedFile), String.class));
			if (ingested.removeAll(discarded)) {
				// 先写临时文件再原子替换，与 Python 侧 _atomic_write_text 语义一致
				Path tmp = ingestedFile.resolveSibling(ingestedFile.getFileName() + ".tmp");
				Files.writeString(tmp, JSON.toJSONString(ingested));
				try {
					Files.move(tmp, ingestedFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
				} catch (java.nio.file.AtomicMoveNotSupportedException ex) {
					Files.move(tmp, ingestedFile, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		} catch (IOException e) {
			throw new UncheckedIOException("回滚 ingested 清单失败: " + ingestedFile, e);
		}
	}

	/**
	 * 删除任务：运行中/已暂停需先停止；LOADING 任务通过取消标记协作式终止加载循环。
	 * 未开始训练的任务（CREATED/LOADING/READY）同时回收 fork 的版本（与创建失败语义一致）；
	 * 已训练/失败的任务保留版本目录（训练成果可能被模组绑定或被后续任务引用）。
	 *
	 * 操作顺序保证失败可重入：先等待训练循环退出 → 删数据（失败则中止，任务保留可重试）
	 * → 回收版本（失败同样中止并抛出，不留下"记录已删但版本/数据残留"的半提交状态）→ 最后删记录。
	 */
	public synchronized void deleteTask(String taskId) {
		RLTrainingTaskRecord record = findRecord(taskId);
		Assert.isTrue(record.getStatus() != RLTrainingStatus.RUNNING && record.getStatus() != RLTrainingStatus.PAUSED,
				"运行中/已暂停的任务请先停止再删除");
		RLTrainingRunner runner = runnerMap.remove(taskId);
		if (runner != null) {
			runner.stop();
			if (!runner.awaitTermination(Duration.ofSeconds(10))) {
				// 训练循环仍在轮内（Python 训练可能耗时分钟级）：继续删除，滞后落库由 persistQuietly 抑制
				log.warn("RL 任务 {} 训练循环未在 10s 内退出，继续删除", record.displayName());
			}
		}
		if (record.getStatus() == RLTrainingStatus.LOADING) {
			loadCancelRequests.add(taskId);
		}
		dataManager.deleteTaskData(taskId, record.displayName());
		if (record.getStatus() == RLTrainingStatus.CREATED || record.getStatus() == RLTrainingStatus.LOADING
				|| record.getStatus() == RLTrainingStatus.READY) {
			recycleForkedVersion(record.getModelId(), record.getTargetVersion());
		}
		Object lock = taskLock(taskId);
		synchronized (lock) {
			repo.deleteById(taskId);
		}
		taskPersistenceLocks.remove(taskId, lock);
	}

	public RLTrainingTaskVO stop(String taskId) {
		RLTrainingTaskRecord record = findRecord(taskId);
		Assert.isTrue(record.getStatus() == RLTrainingStatus.RUNNING || record.getStatus() == RLTrainingStatus.PAUSED,
				"仅运行中/已暂停的任务可以停止");
		RLTrainingRunner runner = runnerMap.get(taskId);
		if (runner != null) {
			runner.stop();	// 通知执行循环在轮边界停止；当轮指标仍会结算入册
		}
		// 立即反馈停止结果：执行循环在轮边界退出后保持 FINISHED，不再变更状态
		record.setStatus(RLTrainingStatus.FINISHED);
		persist(record);
		notify(record);
		return toVO(record);
	}

	/* ---------------- 启动恢复 ---------------- */

	/** 清空全部训练任务（仅 e2e/dev 环境重置用）；等待训练循环退出后再清理，避免残留线程干扰后续操作 */
	public synchronized void resetAll() {
		runnerMap.values().forEach(RLTrainingRunner::stop);
		runnerMap.values().forEach(runner -> {
			if (!runner.awaitTermination(Duration.ofSeconds(10))) {
				log.warn("RL 任务 {} 训练循环未在重置等待窗口内退出（滞后落库将被抑制）", runner.displayName());
			}
		});
		runnerMap.clear();
		List<RLTrainingTaskRecord> records = new ArrayList<>();
		repo.findAll().forEach(doObj -> records.add(doObj.convertTo()));
		records.forEach(record -> {
			try {
				dataManager.deleteTaskData(record.getTaskId(), record.displayName());
				if (record.getStatus() == RLTrainingStatus.CREATED || record.getStatus() == RLTrainingStatus.LOADING
						|| record.getStatus() == RLTrainingStatus.READY) {
					recycleForkedVersion(record.getModelId(), record.getTargetVersion());
				}
			} catch (Exception e) {
				log.warn("重置清理 RL 任务 {} 残留资源失败: {}", record.displayName(), e.getMessage());
			}
		});
		repo.deleteAll();
	}

	@Override
	public void run(String... args) {
		// 服务重启后训练环境（内存态）无法恢复：RUNNING 任务标记为 PAUSED，等待人工继续（resume 时重建 runner）；
		// LOADING 任务标记回 CREATED，重新加载时按 CSV 文件存在性断点续传
		repo.findAll().forEach(doObj -> {
			RLTrainingTaskRecord record = doObj.convertTo();
			if (record.getStatus() == RLTrainingStatus.RUNNING) {
				record.setStatus(RLTrainingStatus.PAUSED);
				persist(record);
			} else if (record.getStatus() == RLTrainingStatus.LOADING) {
				record.setStatus(RLTrainingStatus.CREATED);
				record.setFailReason("服务重启导致数据加载中断，请重新加载数据");
				persist(record);
			}
		});
	}

	/* ---------------- 内部实现 ---------------- */

	/**
	 * 回收 fork 的版本（不吞异常）：删除版本目录并回退 latest_version。
	 * deleteTask 依赖抛出中止删记录以保证可重试；createTask/resetAll 在调用点自行兜底。
	 */
	private void recycleForkedVersion(String modelId, int version) {
		modelStore.deleteVersion(modelId, version);
	}

	/** 构建 Runner：从本地 CSV 读取各合约全时段数据并缓存于各环境（之后所有 episode 零 I/O） */
	RLTrainingRunner buildRunner(RLTrainingTaskRecord record) throws Exception {
		if(record.getDataLoadedBars() > MAX_BARS_TOTAL) {
			throw new IllegalStateException(String.format(
					"全部合约数据总量 %d 根超出上限 %d 根，请减少合约数量或缩短训练时段", record.getDataLoadedBars(), MAX_BARS_TOTAL));
		}
		if(record.getContracts().size() == 1 && record.getDataLoadedBars() > MAX_BARS_PER_CONTRACT) {
			throw new IllegalStateException(String.format(
					"合约数据量 %d 根超出单合约上限 %d 根，请缩短训练时段", record.getDataLoadedBars(), MAX_BARS_PER_CONTRACT));
		}
		RLStrategy strategy = findRLStrategy(record.getStrategyClass());
		modelStore.syncModel(strategy);	// metadata 可重建：启动训练前确保模型级 metadata 与现场 spec 一致
		LocalDate trainStart = LocalDate.parse(record.getTrainStartDate(), DateTimeConstant.D_FORMAT_FORMATTER);
		LocalDate validationStart = LocalDate.parse(record.getValidationStartDate(), DateTimeConstant.D_FORMAT_FORMATTER);

		List<TradingEnvironment> envs = new ArrayList<>();
		List<RLDataSnapshot> snapshots = new ArrayList<>();
		int idx = 0;
		long totalBars = 0;
		for (String unifiedSymbol : record.getContracts()) {
			long remaining = MAX_BARS_TOTAL - totalBars;
			if(remaining <= 0) {
				throw new IllegalStateException(String.format("全部合约数据总量已达到上限 %d 根，请减少合约数量或缩短训练时段", MAX_BARS_TOTAL));
			}
			IContract ic = mktCenter.getContract(ChannelType.PLAYBACK, unifiedSymbol);
			int loadLimit = (int) Math.min(MAX_BARS_PER_CONTRACT, remaining);
			List<Bar> bars = dataManager.load(record.getTaskId(), ic.contract(), loadLimit);
			// M1 数据全量驻留内存：按剩余配额边读取边校验，并保留结果清单的二次校验
			if (bars.size() > MAX_BARS_PER_CONTRACT) {
				throw new IllegalStateException(String.format(
						"合约 %s 数据量 %d 根超出单合约上限 %d 根，请缩短训练时段", unifiedSymbol, bars.size(), MAX_BARS_PER_CONTRACT));
			}
			totalBars += bars.size();
			if (totalBars > MAX_BARS_TOTAL) {
				throw new IllegalStateException(String.format(
						"全部合约数据总量 %d 根超出上限 %d 根，请减少合约数量或缩短训练时段", totalBars, MAX_BARS_TOTAL));
			}
			snapshots.add(dataSnapshot(ic, bars));
			int trainStartIdx = lowerBound(bars, trainStart);
			int validationStartIdx = lowerBound(bars, validationStart);
			if (validationStartIdx <= trainStartIdx || validationStartIdx >= bars.size()) {
				throw new IllegalStateException(String.format(
						"合约 %s 训练/验证时段划分无效：训练段[%d, %d)，验证段[%d, %d)",
						unifiedSymbol, trainStartIdx, validationStartIdx, validationStartIdx, bars.size()));
			}
			RLAgent agent = new RLAgent(modelStore.modelDir(record.getModelId()), record.getTargetVersion(),
					strategy.rlSpec().preprocessing() == PreprocessType.CUSTOM
							? strategy.rlPreprocessor()
							: null);
			envs.add(new TradingEnvironment(ic, bars, trainStartIdx, validationStartIdx,
					strategy, agent, idx++, "rl-" + record.getTaskId().substring(0, 8),
					new TradingEnvironment.RLEnvConfig(record.getInitBalance(),
							record.getMaxHoldingBars(), record.getRuinThreshold(), record.getMaxEpisodeDays(),
							record.getDefaultVolume() > 0 ? record.getDefaultVolume() : 1)));
		}
		record.setDataSnapshots(snapshots);
		RLVersionMetadata version = modelStore.findVersion(record.getModelId(), record.getTargetVersion()).orElseThrow();
		version.getTraining().setDataSnapshotHash(snapshotHash(snapshots));
		version.save(modelStore.versionDir(record.getModelId(), record.getTargetVersion()));
		return new RLTrainingRunner(record, envs, modelStore, trainExecutor, trainLock,
				() -> findRecord(record.getTaskId()), this::persistQuietly, this::notify);
	}

	private RLDataSnapshot dataSnapshot(IContract ic, List<Bar> bars) {
		Set<Long> timestamps = new HashSet<>();
		long duplicates = 0;
		long invalid = 0;
		MessageDigest digest = newDigest();
		for (Bar bar : bars) {
			if (!timestamps.add(bar.actionTimestamp())) {
				duplicates++;
			}
			if (bar.actionDay() == null || bar.actionTime() == null
					|| !Double.isFinite(bar.openPrice()) || !Double.isFinite(bar.highPrice())
					|| !Double.isFinite(bar.lowPrice()) || !Double.isFinite(bar.closePrice())
					|| !Double.isFinite(bar.volume()) || !Double.isFinite(bar.turnover())) {
				invalid++;
			}
			digest.update(Long.toString(bar.actionTimestamp()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
			for (double value : List.of(bar.openPrice(), bar.highPrice(), bar.lowPrice(), bar.closePrice(),
					bar.volume(), bar.turnover())) {
				digest.update(Double.toString(value).getBytes(java.nio.charset.StandardCharsets.UTF_8));
			}
		}
		return RLDataSnapshot.builder()
				.contract(ic.contract().unifiedSymbol())
				.interval(bars.isEmpty() || bars.get(0).interval() == null ? "M1" : bars.get(0).interval().name())
				.source(ic.dataSource() == null ? "unknown" : ic.dataSource().getClass().getSimpleName())
				.firstDay(bars.isEmpty() ? null : bars.get(0).actionDay().toString())
				.lastDay(bars.isEmpty() ? null : bars.get(bars.size() - 1).actionDay().toString())
				.barCount(bars.size()).duplicateTimestamps(duplicates).invalidBars(invalid)
				.contentHash(java.util.HexFormat.of().formatHex(digest.digest())).build();
	}

	private static String snapshotHash(List<RLDataSnapshot> snapshots) {
		MessageDigest digest = newDigest();
		if (snapshots != null) {
			snapshots.stream().sorted(Comparator.comparing(RLDataSnapshot::getContract))
					.forEach(s -> digest.update((s.getContract() + ":" + s.getContentHash())
							.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		}
		return java.util.HexFormat.of().formatHex(digest.digest());
	}

	private static MessageDigest newDigest() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void validateHyperParams(RLAlgo algo, Map<String, Double> params) {
		for (ComponentField field : RLAlgorithms.hyperParamsOf(algo).getMetaInfo()) {
			Double value = params.get(field.getName());
			if (value == null || !Double.isFinite(value)) {
				throw new IllegalArgumentException("超参数 " + field.getName() + " 取值非法（须为有限数值）: " + value);
			}
			if (value < field.getMin() || value > field.getMax()) {
				throw new IllegalArgumentException("超参数 %s 超出合法范围 [%s, %s]: %s"
						.formatted(field.getName(), field.getMin(), field.getMax(), value));
			}
			if (field.getType() == FieldType.INTEGER && value != Math.rint(value)) {
				throw new IllegalArgumentException("超参数 " + field.getName() + " 必须为整数");
			}
		}
		if (params.get("epsilonStart") < params.get("epsilonEnd")) {
			throw new IllegalArgumentException("起始探索率不能低于最低探索率");
		}
		if (params.get("minBuffer") > params.get("bufferCapacity")) {
			throw new IllegalArgumentException("最小训练样本不能超过经验池容量");
		}
		if (params.get("batchSize") > params.get("bufferCapacity")) {
			throw new IllegalArgumentException("批次大小不能超过经验池容量");
		}
	}

	private RLRoundMetrics parentMetrics(RLTrainingTaskRecord record) {
		if (record.getBaseVersion() <= 0) {
			return null;
		}
		return modelStore.findVersion(record.getModelId(), record.getBaseVersion())
				.map(RLVersionMetadata::getFinalMetrics).orElse(null);
	}

	private List<String> parentComparisonNotes(RLTrainingTaskRecord record) {
		if (record.getBaseVersion() <= 0) {
			return List.of();
		}
		var parent = modelStore.findVersion(record.getModelId(), record.getBaseVersion()).orElse(null);
		var current = modelStore.findVersion(record.getModelId(), record.getTargetVersion()).orElse(null);
		if (parent == null || current == null) {
			return List.of("父版本或当前版本 metadata 不存在");
		}
		List<String> notes = new ArrayList<>();
		if (!Objects.equals(parent.getTraining().getTrainStartDate(), record.getTrainStartDate())
				|| !Objects.equals(parent.getTraining().getValidationStartDate(), record.getValidationStartDate())) {
			notes.add("训练或验证时段不同");
		}
		if (!Objects.equals(parent.getTraining().getContracts(), record.getContracts())) {
			notes.add("合约集合不同");
		}
		if (!Objects.equals(parent.getTraining().getStrategySemanticVersion(), record.getStrategySemanticVersion())) {
			notes.add("策略语义版本不同");
		}
		String parentHash = parent.getTraining().getDataSnapshotHash();
		String currentHash = current.getTraining().getDataSnapshotHash();
		if (parentHash == null || currentHash == null) {
			notes.add("缺少父版本或当前版本的数据快照指纹");
		} else if (!parentHash.equals(currentHash)) {
			notes.add("实际行情数据快照不同");
		}
		return notes;
	}

	private RLRobustnessMetrics robustness(RLTrainingTaskRecord current) {
		String currentHash = snapshotHash(current.getDataSnapshots());
		List<RLTrainingTaskRecord> peers = allRecords().stream()
				.filter(r -> r.getModelId().equals(current.getModelId()))
				.filter(r -> Objects.equals(r.getOptimizationObjective(), current.getOptimizationObjective()))
				.filter(r -> Objects.equals(r.getHyperParams(), current.getHyperParams()))
				.filter(r -> Objects.equals(r.getTrainStartDate(), current.getTrainStartDate()))
				.filter(r -> Objects.equals(r.getValidationStartDate(), current.getValidationStartDate()))
				.filter(r -> Objects.equals(r.getContracts(), current.getContracts()))
				.filter(r -> Objects.equals(r.getTotalRounds(), current.getTotalRounds()))
				.filter(r -> snapshotHash(r.getDataSnapshots()).equals(currentHash))
				.map(r -> new AbstractMap.SimpleEntry<>(r, lastEvaluation(r)))
				.filter(e -> e.getValue() != null)
				.map(e -> {
					RLTrainingTaskRecord r = e.getKey();
					r.setMetrics(List.of(e.getValue()));
					return r;
				}).toList();
		List<Double> returns = peers.stream().map(r -> r.getMetrics().get(0).getEvalReturn())
				.filter(Objects::nonNull).toList();
		double mean = returns.stream().mapToDouble(Double::doubleValue).average().orElse(0);
		return RLRobustnessMetrics.builder()
				.sampleSize(returns.size())
				.taskIds(peers.stream().map(RLTrainingTaskRecord::getTaskId).toList())
				.returnMean(returns.isEmpty() ? null : mean)
				.returnStdDev(returns.isEmpty() ? null : Math.sqrt(returns.stream()
						.mapToDouble(v -> (v - mean) * (v - mean)).average().orElse(0)))
				.returnMin(returns.stream().min(Double::compare).orElse(null))
				.returnMax(returns.stream().max(Double::compare).orElse(null))
				.maxDrawdownMean(peers.stream().map(r -> r.getMetrics().get(0).getEvalMaxDrawdown())
						.filter(Objects::nonNull).mapToDouble(Double::doubleValue).average().orElse(0))
				.independentTestCount((int) peers.stream()
						.filter(r -> r.getMetrics().get(0).getTestEvaluation() != null).count())
				.note(returns.size() < 2 ? "至少需要两个同配置、不同随机种子的完成任务才能评估稳健性"
						: "同配置多任务结果已汇总；样本越少，结论置信度越低")
				.build();
	}

	private static RLRoundMetrics lastEvaluation(RLTrainingTaskRecord record) {
		return record.getMetrics() == null ? null : record.getMetrics().stream()
				.filter(m -> m.getEvalWinRate() != null).reduce((_, b) -> b).orElse(null);
	}

	private List<RLTrainingTaskRecord> allRecords() {
		Iterable<RLTrainingTaskDO> rows = repo.findAll();
		if (rows == null) {
			return List.of();
		}
		List<RLTrainingTaskRecord> result = new ArrayList<>();
		rows.forEach(row -> result.add(row.convertTo()));
		return result;
	}

	private static int lowerBound(List<Bar> bars, LocalDate date) {
		int lo = 0, hi = bars.size();
		while (lo < hi) {
			int mid = (lo + hi) >>> 1;
			if (bars.get(mid).actionDay().isBefore(date)) {
				lo = mid + 1;
			} else {
				hi = mid;
			}
		}
		return lo;
	}

	private RLStrategy findRLStrategy(String strategyClass) {
		return appCtx.getBeansWithAnnotation(StrategicComponent.class).values().stream()
				.filter(bean -> bean.getClass().getName().equals(strategyClass))
				.filter(RLStrategy.class::isInstance)
				.map(RLStrategy.class::cast)
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException(
						"RL 策略不存在或未实现 RLStrategy 接口: " + strategyClass));
	}

	private String modelIdOf(RLModelMetadata meta) {
		// 模型 ID 即模型目录名；syncModel 保证 name == 目录名 == 策略 modelName()
		return meta.getName();
	}

	private RLTrainingTaskRecord findRecord(String taskId) {
		return repo.findById(taskId)
				.orElseThrow(() -> new IllegalArgumentException("任务不存在: " + taskId))
				.convertTo();
	}

	/** 任务记录读-改-写的任务级锁：整记录 JSON 覆盖式持久化，并发写必须互斥，否则后写覆盖先写 */
	private Object taskLock(String taskId) {
		return taskPersistenceLocks.computeIfAbsent(taskId, _ -> new Object());
	}

	/**
	 * 显式状态变更的同步持久化入口：与 AI 分析状态的读-改-写（updateAnalysisState）互斥。
	 * 调用方持有的 record 可能滞后于库中最新状态（异步加载/训练循环持有旧引用），
	 * 保存前合并仅由 updateAnalysisState 写出的 AI 分析字段，避免覆盖并发产生的 AI 数据。
	 */
	private void persist(RLTrainingTaskRecord record) {
		synchronized (taskLock(record.getTaskId())) {
			repo.findById(record.getTaskId())
					.ifPresent(latestDO -> mergeAnalysisState(record, latestDO.convertTo()));
			repo.save(RLTrainingTaskDO.convertFrom(record));
		}
	}

	private static void mergeAnalysisState(RLTrainingTaskRecord record, RLTrainingTaskRecord latest) {
		record.setAiAnalysis(latest.getAiAnalysis());
		record.setAnalysisHistory(latest.getAnalysisHistory());
		record.setAnalysisMessages(latest.getAnalysisMessages());
	}

	/**
	 * 用户显式指令状态（暂停/停止）不得被异步线程持有的旧快照覆盖回 RUNNING：
	 * pause/stop 落库后，运行中的那一轮结算时仍携带 RUNNING 旧状态，
	 * 若不加守卫会短暂回翻状态，导致紧随其后的 resume 断言失败
	 */
	private static void adoptUserIntentStatus(RLTrainingTaskRecord record, RLTrainingTaskRecord latest) {
		if (record.getStatus() == RLTrainingStatus.RUNNING
				&& (latest.getStatus() == RLTrainingStatus.PAUSED || latest.getStatus() == RLTrainingStatus.FINISHED)) {
			record.setStatus(latest.getStatus());
		}
	}

	void persistQuietly(RLTrainingTaskRecord record) {
		try {
			synchronized (taskLock(record.getTaskId())) {
				// 任务已删除时拒绝落库：异步线程（加载/训练循环）的滞后 save 会把已删记录重新插入（复活）
				if (!repo.existsById(record.getTaskId())) {
					return;
				}
				repo.findById(record.getTaskId())
						.ifPresent(latestDO -> {
							RLTrainingTaskRecord latest = latestDO.convertTo();
							mergeAnalysisState(record, latest);
							// 分析反馈由用户操作与 AI 回填两条路径并发写入，旧快照不得整段覆盖
							record.setAnalysisFeedback(latest.getAnalysisFeedback());
							adoptUserIntentStatus(record, latest);
						});
				repo.save(RLTrainingTaskDO.convertFrom(record));
			}
		} catch (Exception e) {
			log.warn("RL 任务状态持久化失败: {}", e.getMessage());
		}
	}

	private void notify(RLTrainingTaskRecord record) {
		try {
			// 任务已删除时不再推送，避免前端列表出现幽灵任务
			if (!repo.existsById(record.getTaskId())) {
				return;
			}
			emitterHolder.send(SseEmitter.event().name(SSE_EVENT).data(toVO(record)));
		} catch (Exception e) {
			log.warn("RL 任务状态推送失败: {}", e.getMessage());
		}
	}

	private RLTrainingTaskVO toVO(RLTrainingTaskRecord r) {
		RLRoundMetrics latest = r.getMetrics() == null || r.getMetrics().isEmpty()
				? null
				: r.getMetrics().get(r.getMetrics().size() - 1);
		return RLTrainingTaskVO.builder()
				.taskId(r.getTaskId())
				.strategyClass(r.getStrategyClass())
				.strategyName(r.getStrategyName())
				.modelId(r.getModelId())
				.modelName(r.getModelName())
				.algo(r.getAlgo())
				.baseVersion(r.getBaseVersion())
				.targetVersion(r.getTargetVersion())
				.contracts(r.getContracts())
				.trainStartDate(r.getTrainStartDate())
				.validationStartDate(r.getValidationStartDate())
				.totalRounds(r.getTotalRounds())
				.episodesPerRound(r.getEpisodesPerRound())
				.initBalance(r.getInitBalance())
				.maxHoldingBars(r.getMaxHoldingBars())
				.ruinThreshold(r.getRuinThreshold())
				.maxEpisodeDays(r.getMaxEpisodeDays())
				.defaultVolume(r.getDefaultVolume())
				.status(r.getStatus())
				.currentRound(r.getCurrentRound())
				.dataLoadedContracts(r.getDataLoadedContracts())
				.dataLoadedBars(r.getDataLoadedBars())
				.dataCurrentContract(r.getDataCurrentContract())
				.createdAt(r.getCreatedAt())
				.hyperParams(r.getHyperParams())
				.latestAvgReward(latest == null ? null : latest.getAvgReward())
				.latestLoss(latest == null || latest.getLoss() == null || Double.isNaN(latest.getLoss())
						? null : latest.getLoss())
				.failReason(r.getFailReason())
				.testStartDate(r.getTestStartDate())
				.optimizationObjective(r.getOptimizationObjective())
				.maxAcceptableDrawdown(r.getMaxAcceptableDrawdown())
				.minEvalTrades(r.getMinEvalTrades())
				.maxFeeToProfitRatio(r.getMaxFeeToProfitRatio())
				.experimentNote(r.getExperimentNote())
				.strategySemanticVersion(r.getStrategySemanticVersion())
				.build();
	}

}
