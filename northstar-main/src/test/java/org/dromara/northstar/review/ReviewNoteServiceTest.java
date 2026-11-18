package org.dromara.northstar.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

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
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import xyz.redtorch.pb.CoreEnum.DirectionEnum;
import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;
import xyz.redtorch.pb.CoreField.ContractField;
import xyz.redtorch.pb.CoreField.TradeField;

class ReviewNoteServiceTest {

	private IAccountRepository accountRepo;
	private IReviewNoteRepository noteRepo;
	private MarketCenter marketCenter;
	private ReviewNoteService service;

	private static final String ACCOUNT = "acc1";
	private static final String CONTRACT_ID = "rb2505@SHFE@FUTURES@CTP";

	private DealRecord deal = dealOf("T1", "T2", 2000);

	@BeforeEach
	void setUp() {
		accountRepo = mock(IAccountRepository.class);
		noteRepo = mock(IReviewNoteRepository.class);
		marketCenter = mock(MarketCenter.class);
		IContract iContract = mock(IContract.class);
		when(iContract.contract()).thenReturn(Contract.builder()
				.contractId(CONTRACT_ID).unifiedSymbol("rb2505@SHFE@FUTURES").symbol("rb2505")
				.priceTick(1).multiplier(10).build());
		when(marketCenter.getContract(any(Identifier.class))).thenReturn(iContract);
		service = new ReviewNoteService();
		ReflectionTestUtils.setField(service, "accountRepo", accountRepo);
		ReflectionTestUtils.setField(service, "noteRepo", noteRepo);
		ReflectionTestUtils.setField(service, "marketCenter", marketCenter);
		when(accountRepo.findDealRecords(ACCOUNT)).thenReturn(List.of(deal));
	}

	static DealRecord dealOf(String openTradeId, String closeTradeId, double profit) {
		return dealOf(openTradeId, closeTradeId, profit, 1_000_000, 2_000_000);
	}

	static DealRecord dealOf(String openTradeId, String closeTradeId, double profit, long openTs, long closeTs) {
		ContractField contract = ContractField.newBuilder()
				.setContractId(CONTRACT_ID).setName("螺纹钢2505").setSymbol("rb2505").build();
		TradeField open = TradeField.newBuilder()
				.setTradeId(openTradeId).setContract(contract).setDirection(DirectionEnum.D_Buy)
				.setVolume(2).setPrice(3500).setTradeTimestamp(openTs).build();
		TradeField close = TradeField.newBuilder()
				.setTradeId(closeTradeId).setContract(contract).setDirection(DirectionEnum.D_Sell)
				.setVolume(2).setPrice(3600).setTradeTimestamp(closeTs).build();
		return DealRecord.builder()
				.accountName(ACCOUNT).dealProfit(profit).transactionFee(10)
				.openTrade(open.toByteArray()).closeTrade(close.toByteArray())
				.build();
	}

	private ReviewNote noteOf(Verdict verdict, String openReason) {
		return new ReviewNote("note-1", ACCOUNT, "T1", "T2", CONTRACT_ID, PositionDirectionEnum.PD_Long,
				2, 3500, 3600, 1_000_000, 2_000_000, 2000, 10, List.of(), verdict,
				openReason, null, List.of(), null, SummaryStatus.NONE, 1, 1);
	}

	@Test
	void listRecords_shouldMergeDealWithNote() {
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of(noteOf(Verdict.POSITIVE, "突破入场")));
		List<ReviewRecordVO> records = service.listRecords(ACCOUNT, null, null, null, null, null, null);
		assertThat(records).hasSize(1);
		ReviewRecordVO vo = records.getFirst();
		assertThat(vo.openTradeId()).isEqualTo("T1");
		assertThat(vo.closeTradeId()).isEqualTo("T2");
		assertThat(vo.direction()).isEqualTo(PositionDirectionEnum.PD_Long);
		assertThat(vo.outcome()).isEqualTo(Outcome.WIN);
		assertThat(vo.reviewState()).isEqualTo(ReviewState.POSITIVE);
		assertThat(vo.noteId()).isEqualTo("note-1");
	}

	@Test
	void listRecords_shouldMarkUnreviewedAndPendingVerdict() {
		ReviewNote pending = noteOf(null, "写了理由但未判定");
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of(pending));
		ReviewRecordVO vo = service.listRecords(ACCOUNT, null, null, null, null, null, null).getFirst();
		assertThat(vo.reviewState()).isEqualTo(ReviewState.PENDING_VERDICT);

		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of());
		vo = service.listRecords(ACCOUNT, null, null, null, null, null, null).getFirst();
		assertThat(vo.reviewState()).isEqualTo(ReviewState.UNREVIEWED);
		assertThat(vo.noteId()).isNull();
	}

	@Test
	void listRecords_shouldJudgeBreakevenByTwoTicks() {
		// 2手 × 10乘数 × 1跳 × 2 = 40 阈值；盈亏 30 判定持平
		when(accountRepo.findDealRecords(ACCOUNT)).thenReturn(List.of(dealOf("T1", "T2", 30)));
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of());
		ReviewRecordVO vo = service.listRecords(ACCOUNT, null, null, null, null, null, null).getFirst();
		assertThat(vo.outcome()).isEqualTo(Outcome.BREAKEVEN);
	}

	@Test
	void listRecords_shouldFilterByReviewStateAndOutcome() {
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of());
		assertThat(service.listRecords(ACCOUNT, null, Outcome.LOSS, null, null, null, null)).isEmpty();
		assertThat(service.listRecords(ACCOUNT, null, Outcome.WIN, null, null, null, null)).hasSize(1);
		assertThat(service.listRecords(ACCOUNT, "其他合约", null, null, null, null, null)).isEmpty();
	}

	@Test
	void saveNote_shouldUpsertIdempotently() {
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of());
		ReviewNoteDTO dto = new ReviewNoteDTO(ACCOUNT, "T1", "T2", null, null, Verdict.POSITIVE, "理由A", "理由B",
				List.of("突破入场"), List.of());
		ReviewNote saved = service.saveNote(dto);
		assertThat(saved.id()).isNotBlank();
		assertThat(saved.contractId()).isEqualTo(CONTRACT_ID);
		assertThat(saved.direction()).isEqualTo(PositionDirectionEnum.PD_Long);
		assertThat(saved.summaryStatus()).isEqualTo(SummaryStatus.NONE);

		// 同关联键再次提交：复用原 ID 更新而非新建
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of(saved));
		ReviewNote updated = service.saveNote(new ReviewNoteDTO(ACCOUNT, "T1", "T2", null, null, Verdict.NEGATIVE,
				"理由A改", "理由B", List.of(), List.of()));
		assertThat(updated.id()).isEqualTo(saved.id());
		assertThat(updated.verdict()).isEqualTo(Verdict.NEGATIVE);
		assertThat(updated.openReason()).isEqualTo("理由A改");
	}

	@Test
	void saveNote_shouldRejectMissingDeal() {
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of());
		ReviewNoteDTO dto = new ReviewNoteDTO(ACCOUNT, "不存在", "T2", null, null, Verdict.POSITIVE, "a", "b",
				List.of(), List.of());
		assertThatThrownBy(() -> service.saveNote(dto)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void saveNote_shouldDisambiguateDuplicatedTradeIdsByTimestamp() {
		// 成交号跨交易日重复：同一账号存在两条 T1/T2 的开平仓记录
		DealRecord earlier = dealOf("T1", "T2", 100, 1_000_000, 2_000_000);
		DealRecord later = dealOf("T1", "T2", 200, 3_000_000, 4_000_000);
		when(accountRepo.findDealRecords(ACCOUNT)).thenReturn(List.of(earlier, later));
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of());

		// 未携带时间戳：拒绝猜测
		ReviewNoteDTO ambiguous = new ReviewNoteDTO(ACCOUNT, "T1", "T2", null, null, Verdict.POSITIVE, "a", "b",
				List.of(), List.of());
		assertThatThrownBy(() -> service.saveNote(ambiguous)).isInstanceOf(IllegalArgumentException.class);

		// 携带时间戳：命中较晚的那条，冗余字段随之变化
		ReviewNote saved = service.saveNote(new ReviewNoteDTO(ACCOUNT, "T1", "T2", 3_000_000L, 4_000_000L,
				Verdict.POSITIVE, "a", "b", List.of(), List.of()));
		assertThat(saved.openTimestamp()).isEqualTo(3_000_000L);
		assertThat(saved.profit()).isEqualTo(200);
	}

	@Test
	void listRecords_shouldSkipDealWithUnknownDirection() {
		ContractField contract = ContractField.newBuilder()
				.setContractId(CONTRACT_ID).setName("螺纹钢2505").setSymbol("rb2505").build();
		TradeField open = TradeField.newBuilder()
				.setTradeId("BAD1").setContract(contract).setDirection(DirectionEnum.D_Unknown)
				.setVolume(1).setPrice(1).setTradeTimestamp(1_000_000).build();
		TradeField close = TradeField.newBuilder()
				.setTradeId("BAD2").setContract(contract).setDirection(DirectionEnum.D_Sell)
				.setVolume(1).setPrice(1).setTradeTimestamp(2_000_000).build();
		DealRecord badDeal = DealRecord.builder()
				.accountName(ACCOUNT).dealProfit(0).transactionFee(0)
				.openTrade(open.toByteArray()).closeTrade(close.toByteArray())
				.build();
		when(accountRepo.findDealRecords(ACCOUNT)).thenReturn(List.of(badDeal, deal));
		when(noteRepo.findByAccount(ACCOUNT)).thenReturn(List.of());

		// 方向异常的脏数据被跳过，其余记录正常返回
		assertThat(service.listRecords(ACCOUNT, null, null, null, null, null, null)).hasSize(1);
	}

	@Test
	void updateSummary_shouldTransitStatus() {
		ReviewNote note = noteOf(null, null);
		when(noteRepo.findById("note-1")).thenReturn(Optional.of(note));
		ReviewNote updated = service.updateSummary("note-1", "总结正文", SummaryStatus.CONFIRMED);
		assertThat(updated.summary()).isEqualTo("总结正文");
		assertThat(updated.summaryStatus()).isEqualTo(SummaryStatus.CONFIRMED);
	}

	@Test
	void cleanupOrphanNotes_shouldDeleteNotesWithoutDeal() {
		ReviewNote orphan = new ReviewNote("orphan-1", ACCOUNT, "X1", "X2", CONTRACT_ID,
				PositionDirectionEnum.PD_Long, 1, 1, 1, 1, 2, 0, 0, List.of(), null,
				null, null, List.of(), null, SummaryStatus.NONE, 1, 1);
		when(noteRepo.findAll()).thenReturn(List.of(orphan, noteOf(Verdict.POSITIVE, "有效")));
		service.cleanupOrphanNotes();
		ArgumentCaptor<List<String>> captor = ArgumentCaptor.forClass(List.class);
		Mockito.verify(noteRepo).deleteByIds(captor.capture());
		assertThat(captor.getValue()).containsExactly("orphan-1");
	}
}
