package org.dromara.northstar.app.rl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.dromara.northstar.common.model.DealRecord;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.rl.RLEvaluationMetrics;
import org.dromara.northstar.common.IDataSource;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.rl.agent.RLAgent;
import org.dromara.northstar.rl.env.AdvanceResult;
import org.dromara.northstar.rl.env.MarketReplay;
import org.dromara.northstar.rl.experience.ExperienceStore;
import org.dromara.northstar.rl.experience.Transition;
import org.dromara.northstar.strategy.rl.EpisodeEnd;
import org.dromara.northstar.strategy.rl.PreprocessType;
import org.dromara.northstar.strategy.rl.RLRewardContext;
import org.dromara.northstar.strategy.rl.RLStatePreprocessor;
import org.dromara.northstar.strategy.rl.RLStrategy;
import org.dromara.northstar.strategy.rl.TradeAction;

import lombok.extern.slf4j.Slf4j;
import xyz.redtorch.pb.CoreField.TradeField;

/** 单合约训练环境，负责采样、评估以及分析所需的分布统计。 */
@Slf4j
public class TradingEnvironment {

	public record RLEnvConfig(double initBalance, int maxHoldingBars, double ruinThreshold,
			int maxEpisodeDays, double defaultVolume) {
	}

	public record SampleStats(double cumulativeReward, int transitions, long totalDt, int episodes, int formalBars,
			int zeroSampleEpisodes, int warmupIncompleteEpisodes, int terminatedEpisodes, int truncatedEpisodes,
			int trainingTrades, int zeroTradeEpisodes, double episodeReturn,
			Map<String, Integer> actionCounts, Map<String, Integer> explorationActionCounts,
			Map<String, Integer> exploitationActionCounts, List<Double> rewards, List<float[]> states,
			RLEvaluationMetrics evaluation) {

		public SampleStats(double cumulativeReward, int transitions, long totalDt, int episodes, int formalBars) {
			this(cumulativeReward, transitions, totalDt, episodes, formalBars, 0, 0, 0, 0, 0, 0, 0,
					Map.of(), Map.of(), Map.of(), List.of(), List.of(), null);
		}
	}

	public record EvalOutcome(List<DealRecord> deals, double initBalance, double finalEquity,
			RLEvaluationMetrics evaluation) {
		public EvalOutcome(List<DealRecord> deals, double initBalance, double finalEquity) {
			this(deals, initBalance, finalEquity, null);
		}
	}

	private record ActionChoice(TradeAction action, boolean exploration) {
	}

	private final Contract contract;
	private final MarketReplay replay;
	private final List<Bar> bars;
	private final int trainStartIdx;
	private final int validationStartIdx;
	private final RLStrategy strategyTemplate;
	private final RLAgent agent;
	private final RLStatePreprocessor preprocessor;
	private final int contractIdx;
	private final String moduleNamePrefix;
	private final IDataSource dataSource;
	private final RLEnvConfig config;

	public TradingEnvironment(IContract ic, List<Bar> ascendingBars, int trainStartIdx, int validationStartIdx,
			RLStrategy strategyTemplate, RLAgent agent, int contractIdx, String moduleNamePrefix, RLEnvConfig config) {
		this.contract = ic.contract();
		this.replay = new MarketReplay(ascendingBars);
		this.bars = ascendingBars;
		this.trainStartIdx = trainStartIdx;
		this.validationStartIdx = validationStartIdx;
		this.strategyTemplate = strategyTemplate;
		this.agent = agent;
		this.preprocessor = strategyTemplate.rlSpec().preprocessing() == PreprocessType.CUSTOM
				? strategyTemplate.rlPreprocessor() : null;
		this.contractIdx = contractIdx;
		this.moduleNamePrefix = moduleNamePrefix;
		this.dataSource = ic.dataSource();
		this.config = config;
	}

	public SampleStats sample(Random rng, int episodes, double epsilon, int round, ExperienceStore store) {
		double cumReward = 0;
		int transitions = 0;
		long totalDt = 0;
		int formalBars = 0;
		int zeroSampleEpisodes = 0;
		int warmupIncompleteEpisodes = 0;
		int terminatedEpisodes = 0;
		int truncatedEpisodes = 0;
		int trainingTrades = 0;
		int zeroTradeEpisodes = 0;
		double episodeReturn = 0;
		Map<String, Integer> actions = new HashMap<>();
		Map<String, Integer> exploration = new HashMap<>();
		Map<String, Integer> exploitation = new HashMap<>();
		List<Double> rewards = new ArrayList<>();
		List<float[]> states = new ArrayList<>();
		for (int ep = 0; ep < episodes; ep++) {
			int startIdx = trainStartIdx + rng.nextInt(Math.max(1, validationStartIdx - trainStartIdx - 1));
			SampleStats stats = runEpisode(startIdx, episodeLength(startIdx), epsilon, round, store, rng, false);
			cumReward += stats.cumulativeReward();
			transitions += stats.transitions();
			totalDt += stats.totalDt();
			formalBars += stats.formalBars();
			zeroSampleEpisodes += stats.zeroSampleEpisodes();
			warmupIncompleteEpisodes += stats.warmupIncompleteEpisodes();
			terminatedEpisodes += stats.terminatedEpisodes();
			truncatedEpisodes += stats.truncatedEpisodes();
			trainingTrades += stats.trainingTrades();
			zeroTradeEpisodes += stats.zeroTradeEpisodes();
			episodeReturn += stats.episodeReturn();
			merge(actions, stats.actionCounts());
			merge(exploration, stats.explorationActionCounts());
			merge(exploitation, stats.exploitationActionCounts());
			rewards.addAll(stats.rewards());
			states.addAll(stats.states());
		}
		return new SampleStats(cumReward, transitions, totalDt, episodes, formalBars, zeroSampleEpisodes,
				warmupIncompleteEpisodes, terminatedEpisodes, truncatedEpisodes, trainingTrades, zeroTradeEpisodes,
				episodeReturn, actions, exploration, exploitation, rewards, states, null);
	}

	private int episodeLength(int startIdx) {
		LocalDate deadline = bars.get(startIdx).actionDay().plusDays(config.maxEpisodeDays());
		int end = startIdx;
		while (end < validationStartIdx && bars.get(end).actionDay().isBefore(deadline)) {
			end++;
		}
		return Math.max(1, end - startIdx);
	}

	public double avgBarsPerDay() {
		long days = bars.stream().map(Bar::actionDay).distinct().count();
		return days == 0 ? 0 : (double) bars.size() / days;
	}

	public EvalOutcome evaluate() {
		return evaluateAt(validationStartIdx);
	}

	public EvalOutcome evaluateTest(String testStartDate) {
		LocalDate date = LocalDate.parse(testStartDate);
		int lo = 0;
		int hi = bars.size();
		while (lo < hi) {
			int mid = (lo + hi) >>> 1;
			if (bars.get(mid).actionDay().isBefore(date)) {
				lo = mid + 1;
			} else {
				hi = mid;
			}
		}
		return lo >= bars.size() ? null : evaluateAt(lo);
	}

	private EvalOutcome evaluateAt(int startIdx) {
		if (!agent.isReady()) {
			return null;
		}
		String moduleName = moduleNamePrefix + "-eval-" + startIdx;
		RLModuleSandbox sandbox = RLModuleSandbox.create(moduleName, strategyTemplate, contract,
				config.initBalance(), config.defaultVolume(), dataSource);
		replay.locate(startIdx, replay.size() - startIdx);
		SampleStats stats = runLoop(sandbox, startIdx, moduleName, 0.0, 0, null, new Random(0), true);
		return new EvalOutcome(sandbox.accountRepo().findDealRecords(moduleName), config.initBalance,
				sandbox.equity(), stats.evaluation());
	}

	private SampleStats runEpisode(int startIdx, int length, double epsilon, int round,
			ExperienceStore store, Random rng, boolean greedy) {
		String moduleName = "%s-r%d-c%d".formatted(moduleNamePrefix, round, contractIdx);
		RLModuleSandbox sandbox = RLModuleSandbox.create(moduleName, strategyTemplate, contract,
				config.initBalance(), config.defaultVolume(), dataSource);
		replay.locate(startIdx, length);
		return runLoop(sandbox, startIdx, moduleName, epsilon, round, store, rng, greedy);
	}

	private SampleStats runLoop(RLModuleSandbox sandbox, int episodeStartIdx, String moduleName,
			double epsilon, int round, ExperienceStore store, Random rng, boolean greedy) {
		RLStrategy strategy = sandbox.strategy();
		EpisodeAccumulator acc = new EpisodeAccumulator(greedy);
		sandbox.setEnabled(false);
		LocalDate episodeStartDay = bars.get(episodeStartIdx).actionDay();
		float[] s = null;
		TradeAction a = null;
		double prevEquity = 0;
		int decisionCursor = -1;
		AdvanceResult r;
		while ((r = replay.advanceBar()) != AdvanceResult.EXHAUSTED) {
			sandbox.feed(replay.currentBar());
			acc.recordEquity(sandbox, replay.currentBar());
			if (!sandbox.context().isEnabled()) {
				if (!strategy.isWarmupCompleted(contract)) {
					continue;
				}
				sandbox.setEnabled(true);
				log.info("RL episode 预热完成：模组[{}] 实际开始日={} 预热完成日={}（开局喂数{}根bar）",
						moduleName, episodeStartDay, replay.currentBar().actionDay(), replay.cursor() - episodeStartIdx + 1);
			}
			acc.formalBars++;
			if (s == null) {
				s = strategy.observe(contract);
				ActionChoice choice = chooseAction(s, epsilon, rng, greedy);
				a = choice.action();
				acc.recordAction(choice);
				strategy.onAction(a, contract);
				prevEquity = sandbox.equity();
				decisionCursor = replay.cursor();
				continue;
			}
			int dt = replay.cursor() - decisionCursor;
			boolean ruin = sandbox.equity() < config.initBalance() * (1 - config.ruinThreshold());
			if (ruin || strategy.shouldObserve(contract) || dt >= config.maxHoldingBars()) {
				float[] ns = strategy.observe(contract);
				double currEquity = sandbox.equity();
				RLRewardContext rewardCtx = new RLRewardContext(prevEquity, currEquity,
						sandbox.drainIntervalTrades(), dt, ruin ? EpisodeEnd.TERMINATED : EpisodeEnd.NONE);
				double reward = strategy.reward(rewardCtx);
				if (store != null) {
					store.append(round, contractIdx, new Transition(toNetworkSpace(s), a.ordinal(), (float) reward,
							toNetworkSpace(ns), dt, ruin));
				}
				acc.recordTransition(s, reward, dt);
				if (ruin) {
					sandbox.forceClose();
					return acc.build(sandbox, config, contract, false, true, false);
				}
				s = ns;
				ActionChoice choice = chooseAction(s, epsilon, rng, greedy);
				a = choice.action();
				acc.recordAction(choice);
				strategy.onAction(a, contract);
				prevEquity = currEquity;
				decisionCursor = replay.cursor();
			}
		}
		boolean warmupIncomplete = !sandbox.context().isEnabled();
		if (warmupIncomplete) {
			log.warn("RL episode 预热未完成：模组[{}] 实际开始日={}，策略 isWarmupCompleted 恒为 false，本局零采样",
					moduleName, episodeStartDay);
		}
		if (s != null) {
			sandbox.forceClose();
			int dt = Math.max(1, replay.cursor() - decisionCursor);
			float[] ns = strategy.observe(contract);
			double currEquity = sandbox.equity();
			double reward = strategy.reward(new RLRewardContext(prevEquity, currEquity,
					sandbox.drainIntervalTrades(), dt, EpisodeEnd.TRUNCATED));
			if (store != null) {
				store.append(round, contractIdx, new Transition(toNetworkSpace(s), a.ordinal(), (float) reward,
						toNetworkSpace(ns), dt, false));
			}
			acc.recordTransition(s, reward, dt);
		}
		return acc.build(sandbox, config, contract, warmupIncomplete, false, !warmupIncomplete);
	}

	public int stateDim() {
		return strategyTemplate.rlSpec().stateDim();
	}

	public List<String> featureNames() {
		return strategyTemplate.rlSpec().features().stream().map(f -> f.name()).toList();
	}

	public String unifiedSymbol() {
		return contract.unifiedSymbol();
	}

	public void markAgentStale() {
		agent.markStale();
	}

	public void reloadAgent() {
		agent.reload();
	}

	public void closeQuietly() {
		try {
			agent.close();
		} catch (Exception e) {
			log.warn("关闭 RLAgent 失败: {}", e.getMessage());
		}
	}

	private float[] toNetworkSpace(float[] raw) {
		return preprocessor == null ? raw : preprocessor.apply(raw);
	}

	private ActionChoice chooseAction(float[] state, double epsilon, Random rng, boolean greedy) {
		TradeAction[] actions = TradeAction.values();
		if (greedy && agent.isReady()) {
			return new ActionChoice(agent.act(state), false);
		}
		if (!agent.isReady() || rng.nextDouble() < epsilon) {
			return new ActionChoice(actions[rng.nextInt(actions.length)], true);
		}
		return new ActionChoice(agent.act(state), false);
	}

	private static void merge(Map<String, Integer> target, Map<String, Integer> source) {
		source.forEach((k, v) -> target.merge(k, v, Integer::sum));
	}

	private static class EpisodeAccumulator {
		private final boolean evaluation;
		private double cumulativeReward;
		private int transitions;
		private long totalDt;
		private int formalBars;
		private double peakEquity = Double.NEGATIVE_INFINITY;
		private double maxDrawdown;
		private String peakTime;
		private String drawdownStart;
		private String drawdownEnd;
		private int exposedBars;
		private final Map<String, Integer> actions = new HashMap<>();
		private final Map<String, Integer> exploration = new HashMap<>();
		private final Map<String, Integer> exploitation = new HashMap<>();
		private final List<Double> rewards = new ArrayList<>();
		private final List<float[]> states = new ArrayList<>();

		private EpisodeAccumulator(boolean evaluation) {
			this.evaluation = evaluation;
		}

		private void recordAction(ActionChoice choice) {
			String name = choice.action().name();
			actions.merge(name, 1, Integer::sum);
			(choice.exploration() ? exploration : exploitation).merge(name, 1, Integer::sum);
		}

		private void recordTransition(float[] state, double reward, int dt) {
			cumulativeReward += reward;
			transitions++;
			totalDt += dt;
			rewards.add(reward);
			states.add(state.clone());
		}

		private void recordEquity(RLModuleSandbox sandbox, Bar bar) {
			if (!evaluation) {
				return;
			}
			double equity = sandbox.equity();
			String time = bar.actionDay() + "T" + bar.actionTime();
			if (equity > peakEquity) {
				peakEquity = equity;
				peakTime = time;
			}
			if (peakEquity > 0) {
				double drawdown = Math.max(0, (peakEquity - equity) / peakEquity * 100);
				if (drawdown > maxDrawdown) {
					maxDrawdown = drawdown;
					drawdownStart = peakTime;
					drawdownEnd = time;
				}
			}
			if (sandbox.hasOpenPosition()) {
				exposedBars++;
			}
		}

		private SampleStats build(RLModuleSandbox sandbox, RLEnvConfig config, Contract contract,
				boolean warmupIncomplete, boolean terminated, boolean truncated) {
			int dealsCount = sandbox.accountRepo().findDealRecords(sandbox.moduleName()).size();
			double episodeReturn = (sandbox.equity() / config.initBalance() - 1) * 100;
			RLEvaluationMetrics eval = evaluation ? evaluation(sandbox, config, contract, dealsCount) : null;
			return new SampleStats(cumulativeReward, transitions, totalDt, 1, formalBars,
					transitions == 0 ? 1 : 0, warmupIncomplete ? 1 : 0, terminated ? 1 : 0, truncated ? 1 : 0,
					dealsCount, dealsCount == 0 ? 1 : 0, episodeReturn, actions, exploration, exploitation,
					rewards, states, eval);
		}

		private RLEvaluationMetrics evaluation(RLModuleSandbox sandbox, RLEnvConfig config, Contract contract,
				int dealsCount) {
			List<DealRecord> deals = sandbox.accountRepo().findDealRecords(sandbox.moduleName());
			double grossProfit = deals.stream().mapToDouble(DealRecord::getDealProfit).filter(v -> v > 0).sum();
			double grossLoss = deals.stream().mapToDouble(DealRecord::getDealProfit).filter(v -> v <= 0).sum();
			double avgWin = deals.stream().mapToDouble(DealRecord::getDealProfit).filter(v -> v > 0).average().orElse(0);
			double avgLoss = deals.stream().mapToDouble(DealRecord::getDealProfit).filter(v -> v <= 0).average().orElse(0);
			double turnover = 0;
			double holdingBars = 0;
			int consecutiveLosses = 0;
			int maxConsecutiveLosses = 0;
			for (DealRecord deal : deals) {
				consecutiveLosses = deal.getDealProfit() <= 0 ? consecutiveLosses + 1 : 0;
				maxConsecutiveLosses = Math.max(maxConsecutiveLosses, consecutiveLosses);
				try {
					TradeField open = deal.convertOpenTrade();
					TradeField close = deal.convertCloseTrade();
					turnover += open.getPrice() * open.getVolume() * contract.multiplier();
					holdingBars += Math.max(0, close.getTradeTimestamp() - open.getTradeTimestamp()) / 60000d;
				} catch (RuntimeException ignored) {
					// 历史或手工构造的成交记录缺少原始字段时，仅跳过持有期和成交额统计。
				}
			}
			return RLEvaluationMetrics.builder()
					.status(dealsCount == 0 ? "NO_TRADES" : grossLoss == 0 ? "NO_LOSSES" : "COMPLETED")
					.trades(dealsCount)
					.winRate(dealsCount == 0 ? 0 : (double) deals.stream().filter(d -> d.getDealProfit() > 0).count() / dealsCount)
					.profitFactor(grossLoss == 0 ? null : avgWin / Math.abs(avgLoss))
					.returnPct((sandbox.equity() / config.initBalance() - 1) * 100)
					.profit(sandbox.equity() - config.initBalance())
					.fee(deals.stream().mapToDouble(DealRecord::getTransactionFee).sum())
					.maxDrawdownPct(maxDrawdown)
					.drawdownStart(drawdownStart)
					.drawdownEnd(drawdownEnd)
					.avgWin(avgWin).avgLoss(avgLoss).grossProfit(grossProfit).grossLoss(grossLoss)
					.turnover(turnover)
					.exposurePct(formalBars == 0 ? 0 : exposedBars * 100d / formalBars)
					.avgHoldingBars(dealsCount == 0 ? null : holdingBars / dealsCount)
					.maxConsecutiveLosses(maxConsecutiveLosses)
					.build();
		}
	}
}
