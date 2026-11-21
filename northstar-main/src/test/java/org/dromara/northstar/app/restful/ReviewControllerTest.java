package org.dromara.northstar.app.restful;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.dromara.northstar.NorthstarApplication;
import org.dromara.northstar.app.rl.RLAnalysisService;
import org.dromara.northstar.common.model.DealRecord;
import org.dromara.northstar.common.model.review.LlmProviderVO;
import org.dromara.northstar.common.model.review.ReviewNote;
import org.dromara.northstar.common.model.review.ReviewRecordVO;
import org.dromara.northstar.common.model.review.ReviewState;
import org.dromara.northstar.common.model.review.SmartStrategy;
import org.dromara.northstar.common.model.review.SmartStrategyVO;
import org.dromara.northstar.common.model.review.Verdict;
import org.dromara.northstar.common.model.rl.RLAnalysisModelCatalogVO;
import org.dromara.northstar.data.IAccountRepository;
import org.dromara.northstar.data.IReviewNoteRepository;
import org.dromara.northstar.data.ISmartStrategyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import xyz.redtorch.pb.CoreEnum.DirectionEnum;
import xyz.redtorch.pb.CoreField.ContractField;
import xyz.redtorch.pb.CoreField.TradeField;

@SpringBootTest(classes = NorthstarApplication.class, value="spring.profiles.active=unittest")
@AutoConfigureMockMvc
@Transactional
class ReviewControllerTest {

	private static final String ACCOUNT = "review-test-acc";

	@Autowired
	MockMvc mvc;

	@Autowired
	IAccountRepository accountRepo;

	@Autowired
	IReviewNoteRepository noteRepo;

	@Autowired
	ISmartStrategyRepository strategyRepo;

	@MockitoBean
	RLAnalysisService analysisService;

	private final JsonMapper mapper = new JsonMapper();

	@AfterEach
	void cleanup() {
		noteRepo.deleteByIds(noteRepo.findByAccount(ACCOUNT).stream().map(ReviewNote::id).toList());
		accountRepo.removeDealRecords(ACCOUNT);
		strategyRepo.findAll().forEach(strategy -> strategyRepo.deleteById(strategy.id()));
	}

	private void saveDeal() {
		ContractField contract = ContractField.newBuilder()
				.setContractId("rb2505@SHFE@FUTURES@CTP").setName("螺纹钢2505").setSymbol("rb2505").build();
		TradeField open = TradeField.newBuilder()
				.setTradeId("RT-T1").setContract(contract).setDirection(DirectionEnum.D_Buy)
				.setVolume(2).setPrice(3500).setTradeTimestamp(1_700_000_000_000L).build();
		TradeField close = TradeField.newBuilder()
				.setTradeId("RT-T2").setContract(contract).setDirection(DirectionEnum.D_Sell)
				.setVolume(2).setPrice(3600).setTradeTimestamp(1_700_000_600_000L).build();
		accountRepo.saveDealRecord(DealRecord.builder()
				.accountName(ACCOUNT).dealProfit(2000).transactionFee(10)
				.openTrade(open.toByteArray()).closeTrade(close.toByteArray())
				.build());
	}

	@Test
	void shouldListMergedRecordsAndManageNoteLifecycle() throws Exception {
		saveDeal();
		// 合并视图：无批注时未复盘
		String result = mvc.perform(MockMvcRequestBuilders.get("/northstar/review/records?accountId=" + ACCOUNT))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		List<ReviewRecordVO> records = mapper.readValue(result, new TypeReference<List<ReviewRecordVO>>(){});
		assertThat(records).hasSize(1);
		assertThat(records.getFirst().openTradeId()).isEqualTo("RT-T1");
		assertThat(records.getFirst().closeTradeId()).isEqualTo("RT-T2");
		assertThat(records.getFirst().reviewState()).isEqualTo(ReviewState.UNREVIEWED);

		// 保存批注（幂等 upsert）
		String noteBody = """
				{"accountId":"%s","openTradeId":"RT-T1","closeTradeId":"RT-T2","verdict":"POSITIVE",
				"openReason":"放量突破前高","closeReason":"到达目标位","tags":["突破入场"],
				"perspectives":[{"interval":"M15","comment":"多头排列"}]}
				""".formatted(ACCOUNT);
		result = mvc.perform(MockMvcRequestBuilders.put("/northstar/review/note")
				.contentType(MediaType.APPLICATION_JSON).content(noteBody))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		ReviewNote note = mapper.readValue(result, ReviewNote.class);
		assertThat(note.id()).isNotBlank();
		assertThat(note.direction().name()).isEqualTo("PD_Long");

		// 同关联键重复提交为更新
		String updateBody = noteBody.replace("放量突破前高", "修改后的开仓理由").replace("POSITIVE", "NEGATIVE");
		result = mvc.perform(MockMvcRequestBuilders.put("/northstar/review/note")
				.contentType(MediaType.APPLICATION_JSON).content(updateBody))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		ReviewNote updated = mapper.readValue(result, ReviewNote.class);
		assertThat(updated.id()).isEqualTo(note.id());
		assertThat(updated.verdict()).isEqualTo(Verdict.NEGATIVE);

		// 列表复盘状态刷新为反例
		result = mvc.perform(MockMvcRequestBuilders.get("/northstar/review/records?accountId=" + ACCOUNT
				+ "&reviewState=NEGATIVE"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		records = mapper.readValue(result, new TypeReference<List<ReviewRecordVO>>(){});
		assertThat(records).hasSize(1);
		assertThat(records.getFirst().noteId()).isEqualTo(note.id());

		// 批注详情 + 确认总结
		mvc.perform(MockMvcRequestBuilders.get("/northstar/review/note/" + note.id()))
				.andExpect(status().isOk());
		result = mvc.perform(MockMvcRequestBuilders.post("/northstar/review/note/" + note.id() + "/confirm")
				.contentType(MediaType.APPLICATION_JSON).content("{\"value\":\"定稿总结\"}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		ReviewNote confirmed = mapper.readValue(result, ReviewNote.class);
		assertThat(confirmed.summaryStatus().name()).isEqualTo("CONFIRMED");
		assertThat(confirmed.summary()).isEqualTo("定稿总结");
	}

	@Test
	void shouldRejectNoteWithoutDeal() throws Exception {
		String noteBody = """
				{"accountId":"%s","openTradeId":"X1","closeTradeId":"X2","verdict":"POSITIVE"}
				""".formatted(ACCOUNT);
		mvc.perform(MockMvcRequestBuilders.put("/northstar/review/note")
				.contentType(MediaType.APPLICATION_JSON).content(noteBody))
				.andExpect(status().isNotAcceptable());
	}

	@Test
	void shouldManageSmartStrategy() throws Exception {
		assertThat(strategyServiceList()).isEmpty();
		strategyRepo.save(new SmartStrategy("st-1", "测试策略", ACCOUNT, "提示词", true,
				List.of(), "KIMI", 1, 1));

		List<SmartStrategyVO> list = strategyServiceList();
		assertThat(list).hasSize(1);
		assertThat(list.getFirst().name()).isEqualTo("测试策略");

		mvc.perform(MockMvcRequestBuilders.get("/northstar/review/strategy/st-1"))
				.andExpect(status().isOk());

		String updateBody = "{\"name\":\"改名策略\",\"enabled\":false}";
		mvc.perform(MockMvcRequestBuilders.put("/northstar/review/strategy/st-1")
				.contentType(MediaType.APPLICATION_JSON).content(updateBody))
				.andExpect(status().isOk());
		assertThat(strategyRepo.findById("st-1").orElseThrow().enabled()).isFalse();
		assertThat(strategyRepo.findById("st-1").orElseThrow().name()).isEqualTo("改名策略");

		mvc.perform(MockMvcRequestBuilders.delete("/northstar/review/strategy/st-1"))
				.andExpect(status().isOk());
		assertThat(strategyRepo.findById("st-1")).isEmpty();
	}

	@Test
	void shouldListProviders() throws Exception {
		String result = mvc.perform(MockMvcRequestBuilders.get("/northstar/review/llm/providers"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		List<LlmProviderVO> providers = mapper.readValue(result, new TypeReference<List<LlmProviderVO>>(){});
		assertThat(providers).hasSize(5);
	}

	@Test
	void shouldListModelsByProvider() throws Exception {
		when(analysisService.models("KIMI")).thenReturn(RLAnalysisModelCatalogVO.builder()
				.provider("KIMI").models(List.of("kimi-latest", "kimi-custom"))
				.configuredModel("kimi-custom").build());
		mvc.perform(MockMvcRequestBuilders.get("/northstar/review/llm/providers/KIMI/models"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.configuredModel").value("kimi-custom"))
				.andExpect(jsonPath("$.models[0]").value("kimi-latest"));
	}

	private List<SmartStrategyVO> strategyServiceList() throws Exception {
		String result = mvc.perform(MockMvcRequestBuilders.get("/northstar/review/strategies"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return mapper.readValue(result, new TypeReference<List<SmartStrategyVO>>(){});
	}
}
