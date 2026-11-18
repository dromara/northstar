package org.dromara.northstar.review;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.dromara.northstar.common.model.DealRecord;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.Outcome;
import org.dromara.northstar.common.model.review.ReviewNote;
import org.dromara.northstar.common.model.review.ReviewNoteDTO;
import org.dromara.northstar.common.model.review.ReviewRecordVO;
import org.dromara.northstar.common.model.review.ReviewState;
import org.dromara.northstar.common.model.review.SummaryStatus;
import org.dromara.northstar.common.model.review.Verdict;
import org.dromara.northstar.data.IAccountRepository;
import org.dromara.northstar.data.IReviewNoteRepository;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import lombok.extern.slf4j.Slf4j;
import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;
import xyz.redtorch.pb.CoreField.TradeField;

/**
 * 复盘批注服务：dealRecord（只读事实）与 ReviewNote（批注）的合并视图、批注的幂等保存与孤儿清理。
 * <p>
 * 批注以 {@code (accountId, openTradeId, closeTradeId)} 为业务唯一键挂接在 dealRecord 上，
 * 本身不创建、不修改、不删除 dealRecord。
 */
@Slf4j
@Service
public class ReviewNoteService {

	@Autowired
	private IAccountRepository accountRepo;

	@Autowired
	private IReviewNoteRepository noteRepo;

	@Autowired
	private MarketCenter marketCenter;

	/**
	 * 复盘记录列表：dealRecord 左连接 ReviewNote，孤儿批注（dealRecord 已清理）不展示
	 */
	public List<ReviewRecordVO> listRecords(String accountId, String contractId, Outcome outcome,
			ReviewState reviewState, String tag, Long fromTime, Long toTime) {
		Assert.hasText(accountId, "accountId 不能为空");
		List<DealRecord> deals = accountRepo.findDealRecords(accountId);
		Map<String, ReviewNote> noteMap = noteRepo.findByAccount(accountId).stream()
				.collect(Collectors.toMap(ReviewNoteService::keyOf, Function.identity(), (a, b) -> a));
		return deals.stream()
				.map(deal -> {
					TradeField openTrade = deal.convertOpenTrade();
					TradeField closeTrade = deal.convertCloseTrade();
					ReviewNote note = noteMap.get(keyOf(accountId, openTrade.getTradeId(), closeTrade.getTradeId(),
							openTrade.getTradeTimestamp(), closeTrade.getTradeTimestamp()));
					return toVO(accountId, deal, note);
				})
				.filter(Objects::nonNull)
				.filter(vo -> contractId == null || contractId.equals(vo.contractId()))
				.filter(vo -> outcome == null || outcome == vo.outcome())
				.filter(vo -> reviewState == null || reviewState == vo.reviewState())
				.filter(vo -> tag == null || (vo.tags() != null && vo.tags().contains(tag)))
				.filter(vo -> fromTime == null || vo.closeTimestamp() >= fromTime)
				.filter(vo -> toTime == null || vo.closeTimestamp() <= toTime)
				.sorted((a, b) -> Long.compare(b.closeTimestamp(), a.closeTimestamp()))
				.toList();
	}

	public ReviewNote getNote(String id) {
		return noteRepo.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("复盘批注不存在: " + id));
	}

	/**
	 * 该账号全部已判定（正例/反例）批注，按开仓时间升序（策略蒸馏输入）
	 */
	public List<ReviewNote> listJudgedNotes(String accountId) {
		Assert.hasText(accountId, "accountId 不能为空");
		return noteRepo.findByAccount(accountId).stream()
				.filter(note -> note.verdict() != null)
				.sorted((a, b) -> Long.compare(a.openTimestamp(), b.openTimestamp()))
				.toList();
	}

	/**
	 * 幂等保存批注：同关联键重复提交为更新；冗余展示字段从 dealRecord 拷贝
	 */
	public synchronized ReviewNote saveNote(ReviewNoteDTO dto) {
		Assert.hasText(dto.accountId(), "accountId 不能为空");
		Assert.hasText(dto.openTradeId(), "openTradeId 不能为空");
		Assert.hasText(dto.closeTradeId(), "closeTradeId 不能为空");
		DealRecord deal = findDeal(dto.accountId(), dto.openTradeId(), dto.closeTradeId(),
				dto.openTimestamp(), dto.closeTimestamp())
				.orElseThrow(() -> new IllegalArgumentException("找不到对应的开平仓记录，可能已被清理"));
		TradeField openTrade = deal.convertOpenTrade();
		TradeField closeTrade = deal.convertCloseTrade();
		long now = System.currentTimeMillis();
		// 以 dealRecord 的成交时间戳为关联键组成部分，避免成交号跨交易日重复时挂错批注
		String dealKey = keyOf(dto.accountId(), openTrade.getTradeId(), closeTrade.getTradeId(),
				openTrade.getTradeTimestamp(), closeTrade.getTradeTimestamp());
		Optional<ReviewNote> existing = noteRepo.findByAccount(dto.accountId()).stream()
				.filter(note -> keyOf(note).equals(dealKey))
				.findFirst();
		ReviewNote note = new ReviewNote(
				existing.map(ReviewNote::id).orElse(UUID.randomUUID().toString()),
				dto.accountId(),
				dto.openTradeId(),
				dto.closeTradeId(),
				openTrade.getContract().getContractId(),
				dirOf(openTrade),
				closeTrade.getVolume(),
				openTrade.getPrice(),
				closeTrade.getPrice(),
				openTrade.getTradeTimestamp(),
				closeTrade.getTradeTimestamp(),
				deal.getDealProfit(),
				deal.getTransactionFee(),
				dto.perspectives() == null ? List.of() : dto.perspectives(),
				dto.verdict(),
				dto.openReason(),
				dto.closeReason(),
				dto.tags() == null ? List.of() : dto.tags(),
				existing.map(ReviewNote::summary).orElse(null),
				existing.map(ReviewNote::summaryStatus).orElse(SummaryStatus.NONE),
				existing.map(ReviewNote::createdAt).orElse(now),
				now);
		noteRepo.save(note);
		return note;
	}

	/**
	 * 更新总结状态（LLM 起草置 DRAFT，用户确认置 CONFIRMED）
	 */
	public synchronized ReviewNote updateSummary(String id, String summary, SummaryStatus status) {
		ReviewNote note = getNote(id);
		ReviewNote updated = new ReviewNote(note.id(), note.accountId(), note.openTradeId(), note.closeTradeId(),
				note.contractId(), note.direction(), note.volume(), note.openPrice(), note.closePrice(),
				note.openTimestamp(), note.closeTimestamp(), note.profit(), note.transactionFee(),
				note.perspectives(), note.verdict(), note.openReason(), note.closeReason(), note.tags(),
				summary, status, note.createdAt(), System.currentTimeMillis());
		noteRepo.save(updated);
		return updated;
	}

	/**
	 * 孤儿批注每日清理：dealRecord 属账户运行时数据，删除网关/模组等场景会被清理，
	 * 留下的批注不再展示，定时清除（清理前打日志）
	 */
	@Scheduled(cron = "0 37 3 * * *")
	public void cleanupOrphanNotes() {
		List<ReviewNote> all = noteRepo.findAll();
		Map<String, List<ReviewNote>> byAccount = all.stream().collect(Collectors.groupingBy(ReviewNote::accountId));
		List<String> orphanIds = byAccount.entrySet().stream()
				.flatMap(entry -> {
					Set<String> dealKeys = accountRepo.findDealRecords(entry.getKey()).stream()
							.map(deal -> {
								TradeField openTrade = deal.convertOpenTrade();
								TradeField closeTrade = deal.convertCloseTrade();
								return keyOf(entry.getKey(), openTrade.getTradeId(), closeTrade.getTradeId(),
										openTrade.getTradeTimestamp(), closeTrade.getTradeTimestamp());
							})
							.collect(Collectors.toSet());
					return entry.getValue().stream()
							.filter(note -> !dealKeys.contains(keyOf(note)))
							.map(note -> {
								log.info("清理孤儿复盘批注：{} {} {}", note.accountId(), note.contractId(), note.id());
								return note.id();
							});
				})
				.toList();
		if(!orphanIds.isEmpty()) {
			log.info("共清理 {} 条孤儿复盘批注", orphanIds.size());
			noteRepo.deleteByIds(orphanIds);
		}
	}

	/**
	 * 按成交号定位 dealRecord。成交号在部分网关上仅保证单交易日唯一（如 CTP 按交易日递增），
	 * 因此同账号可能出现相同成交号的多条记录：调用方携带开/平仓时间戳时据以消歧，
	 * 未携带且命中多条时拒绝猜测、要求调用方补充时间戳
	 */
	Optional<DealRecord> findDeal(String accountId, String openTradeId, String closeTradeId,
			Long openTimestamp, Long closeTimestamp) {
		List<DealRecord> candidates = accountRepo.findDealRecords(accountId).stream()
				.filter(deal -> {
					TradeField openTrade = deal.convertOpenTrade();
					TradeField closeTrade = deal.convertCloseTrade();
					if(!openTradeId.equals(openTrade.getTradeId()) || !closeTradeId.equals(closeTrade.getTradeId())) {
						return false;
					}
					if(openTimestamp != null && openTrade.getTradeTimestamp() != openTimestamp) {
						return false;
					}
					if(closeTimestamp != null && closeTrade.getTradeTimestamp() != closeTimestamp) {
						return false;
					}
					return true;
				})
				.toList();
		if(candidates.size() > 1) {
			throw new IllegalArgumentException("存在多条相同成交号的开平仓记录（成交号跨交易日可能重复），请携带开平仓时间戳以唯一定位");
		}
		return candidates.stream().findFirst();
	}

	private ReviewRecordVO toVO(String accountId, DealRecord deal, ReviewNote note) {
		TradeField openTrade = deal.convertOpenTrade();
		TradeField closeTrade = deal.convertCloseTrade();
		String openTradeId = openTrade.getTradeId();
		String closeTradeId = closeTrade.getTradeId();
		if(openTradeId.isEmpty() || closeTradeId.isEmpty()) {
			// 个别网关实现未填 tradeId 的记录无法稳定关联批注，跳过并在日志中说明
			log.debug("[{}] 开平仓记录缺少 tradeId，跳过复盘合并：{}", accountId, openTrade.getContract().getContractId());
			return null;
		}
		PositionDirectionEnum dir;
		try {
			dir = dirOf(openTrade);
		} catch (IllegalArgumentException e) {
			// 脏数据（方向异常的开仓成交）不应拖垮整个复盘列表
			log.warn("[{}] 开平仓记录方向异常，跳过复盘合并：{} {}", accountId,
					openTrade.getContract().getContractId(), e.getMessage());
			return null;
		}
		double vol = closeTrade.getVolume();
		double profit = deal.getDealProfit();
		return new ReviewRecordVO(
				accountId,
				openTradeId,
				closeTradeId,
				openTrade.getContract().getName(),
				openTrade.getContract().getSymbol(),
				openTrade.getContract().getContractId(),
				dir,
				vol,
				openTrade.getPrice(),
				closeTrade.getPrice(),
				openTrade.getTradeTimestamp(),
				closeTrade.getTradeTimestamp(),
				profit,
				deal.getTransactionFee(),
				outcomeOf(openTrade.getContract().getContractId(), vol, profit),
				note == null ? null : note.id(),
				reviewStateOf(note),
				note == null ? null : note.verdict(),
				note == null ? null : note.tags(),
				note == null ? SummaryStatus.NONE : note.summaryStatus(),
				note == null ? 0 : note.updatedAt());
	}

	static PositionDirectionEnum dirOf(TradeField openTrade) {
		return switch(openTrade.getDirection()) {
			case D_Buy -> PositionDirectionEnum.PD_Long;
			case D_Sell -> PositionDirectionEnum.PD_Short;
			default -> throw new IllegalArgumentException("未知的开仓方向: " + openTrade.getDirection());
		};
	}

	/** |盈亏| < 2 跳价值判定持平（读取侧动态判定，不落库） */
	private Outcome outcomeOf(String contractId, double vol, double profit) {
		double threshold = 0;
		try {
			Contract contract = marketCenter.getContract(Identifier.of(contractId)).contract();
			threshold = 2 * contract.priceTick() * contract.multiplier() * vol;
		} catch (Exception e) {
			log.debug("无法获取合约 {} 的最小变动价位，按 0 阈值判定持平：{}", contractId, e.getMessage());
		}
		if(Math.abs(profit) < 1e-9 || Math.abs(profit) <= threshold) {
			return Outcome.BREAKEVEN;
		}
		return profit > 0 ? Outcome.WIN : Outcome.LOSS;
	}

	private static ReviewState reviewStateOf(ReviewNote note) {
		if(note == null) {
			return ReviewState.UNREVIEWED;
		}
		if(note.verdict() == Verdict.POSITIVE) {
			return ReviewState.POSITIVE;
		}
		if(note.verdict() == Verdict.NEGATIVE) {
			return ReviewState.NEGATIVE;
		}
		boolean hasContent = note.openReason() != null && !note.openReason().isBlank()
				|| note.closeReason() != null && !note.closeReason().isBlank()
				|| note.tags() != null && !note.tags().isEmpty()
				|| note.perspectives() != null && !note.perspectives().isEmpty();
		return hasContent ? ReviewState.PENDING_VERDICT : ReviewState.UNREVIEWED;
	}

	static String keyOf(ReviewNote note) {
		return keyOf(note.accountId(), note.openTradeId(), note.closeTradeId(),
				note.openTimestamp(), note.closeTimestamp());
	}

	/**
	 * 批注关联键：成交号 + 开/平仓时间戳。成交号在部分网关上仅保证单交易日唯一，
	 * 时间戳用于避免跨交易日成交号重复导致批注错挂
	 */
	static String keyOf(String accountId, String openTradeId, String closeTradeId,
			long openTimestamp, long closeTimestamp) {
		return accountId + "#" + openTradeId + "#" + closeTradeId + "#" + openTimestamp + "#" + closeTimestamp;
	}
}
