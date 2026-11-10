package org.dromara.northstar.app.rl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.dromara.northstar.common.model.DealRecord;
import org.dromara.northstar.common.model.rl.RLContractMetrics;
import org.dromara.northstar.common.model.rl.RLEvaluationMetrics;
import org.dromara.northstar.common.model.rl.RLFeatureMetrics;
import org.dromara.northstar.common.model.rl.RLRoundMetrics;
import org.dromara.northstar.strategy.rl.TradeAction;

final class RLMetricsFactory {

	private RLMetricsFactory() {
	}

	static RLContractMetrics contractMetrics(TradingEnvironment env, TradingEnvironment.SampleStats stats,
			TradingEnvironment.EvalOutcome outcome) {
		RLEvaluationMetrics evaluation = outcome == null ? null : outcome.evaluation();
		if (outcome != null && evaluation == null) {
			evaluation = basicEvaluation(outcome);
		}
		return RLContractMetrics.builder()
				.contract(env.unifiedSymbol())
				.transitions(stats.transitions())
				.episodes(stats.episodes())
				.zeroSampleEpisodes(stats.zeroSampleEpisodes())
				.warmupIncompleteEpisodes(stats.warmupIncompleteEpisodes())
				.terminatedEpisodes(stats.terminatedEpisodes())
				.truncatedEpisodes(stats.truncatedEpisodes())
				.formalBars(stats.formalBars())
				.trainingTrades(stats.trainingTrades())
				.zeroTradeEpisodes(stats.zeroTradeEpisodes())
				.cumulativeReward(stats.cumulativeReward())
				.avgEpisodeReward(stats.episodes() == 0 ? null : stats.cumulativeReward() / stats.episodes())
				.avgRewardPerBar(stats.formalBars() == 0 ? null : stats.cumulativeReward() / stats.formalBars())
				.avgEpisodeReturn(stats.episodes() == 0 ? null : stats.episodeReturn() / stats.episodes())
				.actionCounts(stats.actionCounts())
				.explorationActionCounts(stats.explorationActionCounts())
				.exploitationActionCounts(stats.exploitationActionCounts())
				.evaluation(evaluation)
				.build();
	}

	static RLEvaluationMetrics combinedEvaluation(List<TradingEnvironment.EvalOutcome> outcomes) {
		if (outcomes.isEmpty()) {
			return null;
		}
		List<DealRecord> deals = outcomes.stream().flatMap(o -> o.deals().stream()).toList();
		double init = outcomes.stream().mapToDouble(TradingEnvironment.EvalOutcome::initBalance).sum();
		double equity = outcomes.stream().mapToDouble(TradingEnvironment.EvalOutcome::finalEquity).sum();
		RLEvaluationMetrics basic = basicEvaluation(deals, init, equity);
		List<RLEvaluationMetrics> details = outcomes.stream()
				.map(o -> o.evaluation() == null ? basicEvaluation(o) : o.evaluation()).toList();
		basic.setMaxDrawdownPct(details.stream().map(RLEvaluationMetrics::getMaxDrawdownPct)
				.filter(v -> v != null).max(Double::compare).orElse(null));
		details.stream().filter(d -> d.getMaxDrawdownPct() != null)
				.max(Comparator.comparingDouble(RLEvaluationMetrics::getMaxDrawdownPct))
				.ifPresent(d -> {
					basic.setDrawdownStart(d.getDrawdownStart());
					basic.setDrawdownEnd(d.getDrawdownEnd());
				});
		basic.setTurnover(details.stream().map(RLEvaluationMetrics::getTurnover)
				.filter(v -> v != null).mapToDouble(Double::doubleValue).sum());
		basic.setExposurePct(details.stream().map(RLEvaluationMetrics::getExposurePct)
				.filter(v -> v != null).mapToDouble(Double::doubleValue).average().orElse(0));
		int tradesWithHolding = details.stream().filter(d -> d.getAvgHoldingBars() != null)
				.mapToInt(RLEvaluationMetrics::getTrades).sum();
		basic.setAvgHoldingBars(tradesWithHolding == 0 ? null : details.stream()
				.filter(d -> d.getAvgHoldingBars() != null)
				.mapToDouble(d -> d.getAvgHoldingBars() * d.getTrades()).sum() / tradesWithHolding);
		basic.setMaxConsecutiveLosses(details.stream().map(RLEvaluationMetrics::getMaxConsecutiveLosses)
				.filter(v -> v != null).max(Integer::compare).orElse(0));
		return basic;
	}

	static void applyEvaluation(RLRoundMetrics.RLRoundMetricsBuilder builder, RLEvaluationMetrics eval) {
		if (eval == null) {
			return;
		}
		builder.evalStatus(eval.getStatus())
				.evalWinRate(eval.getWinRate())
				.evalProfitFactor(eval.getProfitFactor())
				.evalTrades(eval.getTrades())
				.evalReturn(eval.getReturnPct())
				.evalProfit(eval.getProfit())
				.evalFee(eval.getFee())
				.evalMaxDrawdown(eval.getMaxDrawdownPct())
				.evalDrawdownStart(eval.getDrawdownStart())
				.evalDrawdownEnd(eval.getDrawdownEnd())
				.evalAvgWin(eval.getAvgWin())
				.evalAvgLoss(eval.getAvgLoss())
				.evalGrossProfit(eval.getGrossProfit())
				.evalGrossLoss(eval.getGrossLoss())
				.evalTurnover(eval.getTurnover())
				.evalExposure(eval.getExposurePct())
				.evalAvgHoldingBars(eval.getAvgHoldingBars())
				.evalMaxConsecutiveLosses(eval.getMaxConsecutiveLosses());
	}

	static List<RLFeatureMetrics> featureMetrics(List<String> names, List<float[]> states) {
		List<RLFeatureMetrics> result = new ArrayList<>();
		for (int i = 0; i < names.size(); i++) {
			double sum = 0;
			double sumSq = 0;
			double min = Double.POSITIVE_INFINITY;
			double max = Double.NEGATIVE_INFINITY;
			long valid = 0;
			long invalid = 0;
			for (float[] state : states) {
				if (i >= state.length || !Float.isFinite(state[i])) {
					invalid++;
					continue;
				}
				double value = state[i];
				sum += value;
				sumSq += value * value;
				min = Math.min(min, value);
				max = Math.max(max, value);
				valid++;
			}
			double mean = valid == 0 ? 0 : sum / valid;
			result.add(RLFeatureMetrics.builder()
					.feature(names.get(i)).samples(valid).invalidValues(invalid)
					.mean(valid == 0 ? null : mean)
					.stdDev(valid == 0 ? null : Math.sqrt(Math.max(0, sumSq / valid - mean * mean)))
					.min(valid == 0 ? null : min).max(valid == 0 ? null : max).build());
		}
		return result;
	}

	static double rewardStdDev(List<Double> rewards, double mean) {
		return rewards.isEmpty() ? 0 : Math.sqrt(rewards.stream()
				.mapToDouble(v -> (v - mean) * (v - mean)).average().orElse(0));
	}

	static Map<String, Integer> actionNames(Map<String, Integer> source) {
		Map<String, Integer> result = new java.util.HashMap<>();
		TradeAction[] actions = TradeAction.values();
		source.forEach((key, value) -> {
			try {
				int index = Integer.parseInt(key);
				result.put(index >= 0 && index < actions.length ? actions[index].name() : key, value);
			} catch (NumberFormatException e) {
				result.put(key, value);
			}
		});
		return result;
	}

	private static RLEvaluationMetrics basicEvaluation(TradingEnvironment.EvalOutcome outcome) {
		return basicEvaluation(outcome.deals(), outcome.initBalance(), outcome.finalEquity());
	}

	private static RLEvaluationMetrics basicEvaluation(List<DealRecord> deals, double init, double equity) {
		double grossProfit = deals.stream().mapToDouble(DealRecord::getDealProfit).filter(v -> v > 0).sum();
		double grossLoss = deals.stream().mapToDouble(DealRecord::getDealProfit).filter(v -> v <= 0).sum();
		double avgWin = deals.stream().mapToDouble(DealRecord::getDealProfit).filter(v -> v > 0).average().orElse(0);
		double avgLoss = deals.stream().mapToDouble(DealRecord::getDealProfit).filter(v -> v <= 0).average().orElse(0);
		return RLEvaluationMetrics.builder()
				.status(deals.isEmpty() ? "NO_TRADES" : grossLoss == 0 ? "NO_LOSSES" : "COMPLETED")
				.trades(deals.size())
				.winRate(deals.isEmpty() ? 0 : (double) deals.stream().filter(d -> d.getDealProfit() > 0).count() / deals.size())
				.profitFactor(grossLoss == 0 ? null : avgWin / Math.abs(avgLoss))
				.returnPct(init == 0 ? null : (equity / init - 1) * 100)
				.profit(equity - init)
				.fee(deals.stream().mapToDouble(DealRecord::getTransactionFee).sum())
				.avgWin(avgWin).avgLoss(avgLoss).grossProfit(grossProfit).grossLoss(grossLoss)
				.maxConsecutiveLosses(maxConsecutiveLosses(deals))
				.build();
	}

	private static int maxConsecutiveLosses(List<DealRecord> deals) {
		int current = 0;
		int max = 0;
		for (DealRecord deal : deals) {
			current = deal.getDealProfit() <= 0 ? current + 1 : 0;
			max = Math.max(max, current);
		}
		return max;
	}
}
