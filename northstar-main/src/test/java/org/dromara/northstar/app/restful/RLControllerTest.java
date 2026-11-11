package org.dromara.northstar.app.restful;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.dromara.northstar.NorthstarApplication;
import org.dromara.northstar.app.rl.RLAnalysisService;
import org.dromara.northstar.app.rl.RLTrainingService;
import org.dromara.northstar.common.model.rl.RLAIAnalysisReport;
import org.dromara.northstar.common.model.rl.RLAnalysisCapabilityVO;
import org.dromara.northstar.common.model.rl.RLAnalysisChatRequest;
import org.dromara.northstar.common.model.rl.RLAnalysisModelCatalogVO;
import org.dromara.northstar.common.model.rl.RLAnalysisProviderVO;
import org.dromara.northstar.common.model.rl.RLAnalysisRequest;
import org.dromara.northstar.common.model.rl.RLModelVO;
import org.dromara.northstar.common.model.rl.RLRoundMetrics;
import org.dromara.northstar.common.model.rl.RLStrategyVO;
import org.dromara.northstar.common.model.rl.RLTrainingStatus;
import org.dromara.northstar.common.model.rl.RLTrainingTaskDTO;
import org.dromara.northstar.common.model.rl.RLTrainingTaskDetailVO;
import org.dromara.northstar.common.model.rl.RLTrainingTaskVO;
import org.dromara.northstar.strategy.example.RlTestStrategy;
import org.dromara.northstar.strategy.rl.RLAlgo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.alibaba.fastjson2.JSON;

@SpringBootTest(classes = NorthstarApplication.class, value = "spring.profiles.active=unittest")
@AutoConfigureMockMvc
class RLControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private RLTrainingService service;
	@MockitoBean
	private RLAnalysisService analysisService;

	private final RLTrainingTaskVO taskVO = RLTrainingTaskVO.builder()
			.taskId("task-1")
			.strategyClass(RlTestStrategy.class.getName())
			.strategyName("RL测试策略")
			.modelId("dqn-demo")
			.modelName("dqn-demo")
			.algo(RLAlgo.DQN)
			.baseVersion(0)
			.targetVersion(1)
			.contracts(List.of("rb0000@SHFE@FUTURES"))
			.trainStartDate("2023-01-01")
			.validationStartDate("2024-07-01")
			.totalRounds(30)
			.episodesPerRound(20)
			.status(RLTrainingStatus.CREATED)
			.currentRound(3)
			.createdAt(1700000000000L)
			.hyperParams(Map.of("lr", 0.0005, "gamma", 0.99))
			.latestAvgReward(0.12)
			.latestLoss(0.034)
			.build();

	@Test
	void listRLStrategies() throws Exception {
		when(service.rlStrategies()).thenReturn(List.of(RLStrategyVO.builder()
				.name("RL测试策略").className(RlTestStrategy.class.getName()).build()));
		mockMvc.perform(get("/northstar/rl/strategies"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].name").value("RL测试策略"))
				.andExpect(jsonPath("$[0].className").value(RlTestStrategy.class.getName()));
	}

	@Test
	void listModels() throws Exception {
		when(service.models()).thenReturn(List.of(RLModelVO.builder()
				.modelId("dqn-demo").name("dqn-demo").algo(RLAlgo.DQN)
				.strategyClass(RlTestStrategy.class.getName())
				.network(RLModelVO.NetworkVO.builder().hidden(List.of(128, 128)).activation("relu").build())
				.hyperParamFields(List.of())
				.versionDetails(List.of(RLModelVO.VersionMetaVO.builder().version(1).hyperParams(Map.of("lr", 0.0005)).build()))
				.latestVersion(1)
				.build()));
		mockMvc.perform(get("/northstar/rl/models"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].modelId").value("dqn-demo"))
				.andExpect(jsonPath("$[0].network.hidden[0]").value(128))
				.andExpect(jsonPath("$[0].versionDetails[0].version").value(1))
				.andExpect(jsonPath("$[0].latestVersion").value(1));
	}

	@Test
	void createTask() throws Exception {
		when(service.createTask(any(RLTrainingTaskDTO.class))).thenReturn(taskVO);
		RLTrainingTaskDTO dto = RLTrainingTaskDTO.builder()
				.strategyClass(RlTestStrategy.class.getName())
				.modelId("dqn-demo")
				.baseVersion(0)
				.contracts(List.of("rb0000@SHFE@FUTURES"))
				.trainStartDate("2023-01-01")
				.validationStartDate("2024-07-01")
				.totalRounds(30)
				.episodesPerRound(20)
				.initBalance(100000d)
				.maxHoldingBars(240)
				.ruinThreshold(0.5)
				.maxEpisodeDays(2000)
				.defaultVolume(1.0)
				.hyperParams(Map.of("lr", 0.0005))
				.build();
		mockMvc.perform(post("/northstar/rl/training")
						.contentType(MediaType.APPLICATION_JSON)
						.content(JSON.toJSONString(dto)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.taskId").value("task-1"))
				.andExpect(jsonPath("$.status").value("CREATED"))
				.andExpect(jsonPath("$.targetVersion").value(1))
				.andExpect(jsonPath("$.latestAvgReward").value(0.12));
	}

	@Test
	void listTasks() throws Exception {
		when(service.listTasks()).thenReturn(List.of(taskVO));
		mockMvc.perform(get("/northstar/rl/training"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].taskId").value("task-1"))
				.andExpect(jsonPath("$[0].currentRound").value(3));
	}

	@Test
	void taskDetail() throws Exception {
		when(service.detail("task-1")).thenReturn(RLTrainingTaskDetailVO.builder()
				.task(taskVO)
				.metrics(List.of(RLRoundMetrics.builder()
						.round(1).avgReward(0.1).cumulativeReward(2.5).loss(0.05)
						.epsilon(0.9).lr(0.0005).avgDecisionInterval(12.5)
						.build()))
				.evalInterval(5)
				.build());
		mockMvc.perform(get("/northstar/rl/training/task-1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.task.taskId").value("task-1"))
				.andExpect(jsonPath("$.metrics[0].round").value(1))
				.andExpect(jsonPath("$.metrics[0].avgDecisionInterval").value(12.5))
				.andExpect(jsonPath("$.evalInterval").value(5));
	}

	@Test
	void updateParams() throws Exception {
		when(service.updateParams(eq("task-1"), anyMap())).thenReturn(taskVO);
		mockMvc.perform(put("/northstar/rl/training/task-1/params")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"lr\":0.001}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.taskId").value("task-1"));
		verify(service).updateParams(eq("task-1"), anyMap());
	}

	@Test
	void loadDataAndStart() throws Exception {
		when(service.loadData("task-1")).thenReturn(taskVO);
		when(service.start("task-1")).thenReturn(taskVO);
		mockMvc.perform(get("/northstar/rl/training/task-1/load-data")).andExpect(status().isOk());
		mockMvc.perform(get("/northstar/rl/training/task-1/start")).andExpect(status().isOk());
		verify(service).loadData("task-1");
		verify(service).start("task-1");
	}

	@Test
	void analysisEndpointsAreSeparated() throws Exception {
		when(analysisService.capability()).thenReturn(RLAnalysisCapabilityVO.builder().defaultProvider("KIMI")
				.providers(List.of(RLAnalysisProviderVO.builder().provider("KIMI").configuredModel("kimi-test").build()))
				.build());
		when(analysisService.models("KIMI")).thenReturn(RLAnalysisModelCatalogVO.builder()
				.provider("KIMI").models(List.of("kimi-test")).configuredModel("kimi-test").build());
		when(analysisService.generate(eq("task-1"), any(RLAnalysisRequest.class)))
				.thenReturn(RLAIAnalysisReport.builder().analysisId("analysis-1").basedOnRound(3).build());
		when(analysisService.chat(eq("task-1"), any(RLAnalysisChatRequest.class)))
				.thenReturn(RLTrainingTaskDetailVO.builder().task(taskVO).build());

		mockMvc.perform(get("/northstar/rl/analysis/capability")).andExpect(status().isOk())
				.andExpect(jsonPath("$.providers[0].provider").value("KIMI"));
		mockMvc.perform(get("/northstar/rl/analysis/providers/KIMI/models")).andExpect(status().isOk())
				.andExpect(jsonPath("$.models[0]").value("kimi-test"));
		mockMvc.perform(post("/northstar/rl/training/task-1/analysis").contentType(MediaType.APPLICATION_JSON)
				.content("{\"round\":3,\"provider\":\"KIMI\",\"model\":\"kimi-test\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.analysisId").value("analysis-1"));
		mockMvc.perform(post("/northstar/rl/training/task-1/analysis/chat").contentType(MediaType.APPLICATION_JSON)
				.content("{\"message\":\"loss?\",\"provider\":\"KIMI\",\"model\":\"kimi-test\",\"round\":3}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.task.taskId").value("task-1"));
	}

	@Test
	void deleteTask() throws Exception {
		doNothing().when(service).deleteTask("task-1");
		mockMvc.perform(delete("/northstar/rl/training/task-1")).andExpect(status().isOk());
		verify(service).deleteTask("task-1");
	}

	@Test
	void pauseResumeStop() throws Exception {
		when(service.pause("task-1")).thenReturn(taskVO);
		when(service.resume("task-1")).thenReturn(taskVO);
		when(service.stop("task-1")).thenReturn(taskVO);
		mockMvc.perform(get("/northstar/rl/training/task-1/pause")).andExpect(status().isOk());
		mockMvc.perform(get("/northstar/rl/training/task-1/resume")).andExpect(status().isOk());
		mockMvc.perform(get("/northstar/rl/training/task-1/stop")).andExpect(status().isOk());
		verify(service).pause("task-1");
		verify(service).resume("task-1");
		verify(service).stop("task-1");
	}
}
