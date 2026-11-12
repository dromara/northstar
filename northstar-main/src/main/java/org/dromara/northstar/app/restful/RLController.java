package org.dromara.northstar.app.restful;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.dromara.northstar.app.rl.RLAnalysisService;
import org.dromara.northstar.app.rl.RLTrainingService;
import org.dromara.northstar.common.model.rl.RLAIAnalysisReport;
import org.dromara.northstar.common.model.rl.RLAnalysisCapabilityVO;
import org.dromara.northstar.common.model.rl.RLAnalysisChatRequest;
import org.dromara.northstar.common.model.rl.RLAnalysisFeedback;
import org.dromara.northstar.common.model.rl.RLAnalysisModelCatalogVO;
import org.dromara.northstar.common.model.rl.RLAnalysisRequest;
import org.dromara.northstar.common.model.rl.RLModelVO;
import org.dromara.northstar.common.model.rl.RLStrategyVO;
import org.dromara.northstar.common.model.rl.RLSuggestionFeedbackRequest;
import org.dromara.northstar.common.model.rl.RLTrainingTaskDTO;
import org.dromara.northstar.common.model.rl.RLTrainingTaskDetailVO;
import org.dromara.northstar.common.model.rl.RLTrainingTaskVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * RL 强化学习训练接口（设计文档 §6.3）。
 */
@RestController
@RequestMapping("northstar/rl")
public class RLController {

	@Autowired
	private RLTrainingService service;
	@Autowired
	private RLAnalysisService analysisService;

	@GetMapping("analysis/capability")
	public RLAnalysisCapabilityVO analysisCapability() {
		return analysisService.capability();
	}

	@GetMapping("analysis/providers/{provider}/models")
	public RLAnalysisModelCatalogVO analysisModels(@PathVariable String provider) {
		return analysisService.models(provider);
	}

	@PostMapping("training/{taskId}/analysis")
	public RLAIAnalysisReport generateAnalysis(@PathVariable String taskId, @RequestBody RLAnalysisRequest request) {
		return analysisService.generate(taskId, request);
	}

	/** 流式报告生成：SSE 实时推送正文/思考增量，done 事件携带最终报告 */
	@PostMapping(value = "training/{taskId}/analysis/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter generateAnalysisStream(@PathVariable String taskId, @RequestBody RLAnalysisRequest request) {
		SseEmitter emitter = new SseEmitter(Duration.ofMinutes(10).toMillis());
		analysisService.generateStreaming(taskId, request, emitter);
		return emitter;
	}

	@PostMapping("training/{taskId}/analysis/chat")
	public RLTrainingTaskDetailVO analysisChat(@PathVariable String taskId, @RequestBody RLAnalysisChatRequest request) {
		return analysisService.chat(taskId, request);
	}

	/** 一键将报告中的某条调参建议通过 function calling 归纳生成分析反馈记录 */
	@PostMapping("training/{taskId}/analysis/feedback")
	public RLTrainingTaskDetailVO suggestionFeedback(@PathVariable String taskId,
			@RequestBody RLSuggestionFeedbackRequest request) {
		return analysisService.generateFeedbackFromSuggestion(taskId, request);
	}

	/** RL 策略列表（仅 RLStrategy 实现类） */
	@GetMapping("strategies")
	public List<RLStrategyVO> rlStrategies() {
		return service.rlStrategies();
	}

	/** 模型列表（含 hyperParamFields、versionDetails、network） */
	@GetMapping("models")
	public List<RLModelVO> models() {
		return service.models();
	}

	/** 创建训练任务（仅参数校验与版本 fork，不加载数据、不启动训练） */
	@PostMapping("training")
	public RLTrainingTaskVO createTask(@RequestBody RLTrainingTaskDTO dto) {
		return service.createTask(dto);
	}

	/** 任务列表 */
	@GetMapping("training")
	public List<RLTrainingTaskVO> listTasks() {
		return service.listTasks();
	}

	/** 任务详情 + 每轮指标 */
	@GetMapping("training/{taskId}")
	public RLTrainingTaskDetailVO detail(@PathVariable String taskId) {
		return service.detail(taskId);
	}

	/** 动态调整超参数（下一轮生效） */
	@PutMapping("training/{taskId}/params")
	public RLTrainingTaskVO updateParams(@PathVariable String taskId, @RequestBody Map<String, Double> params) {
		return service.updateParams(taskId, params);
	}

	@GetMapping("training/{taskId}/load-data")
	public RLTrainingTaskVO loadData(@PathVariable String taskId) {
		return service.loadData(taskId);
	}

	@GetMapping("training/{taskId}/start")
	public RLTrainingTaskVO start(@PathVariable String taskId) {
		return service.start(taskId);
	}

	@GetMapping("training/{taskId}/pause")
	public RLTrainingTaskVO pause(@PathVariable String taskId) {
		return service.pause(taskId);
	}

	@GetMapping("training/{taskId}/resume")
	public RLTrainingTaskVO resume(@PathVariable String taskId) {
		return service.resume(taskId);
	}

	/** 重试失败任务（清理失败轮经验分片后从当前轮断点续训） */
	@GetMapping("training/{taskId}/retry")
	public RLTrainingTaskVO retry(@PathVariable String taskId) {
		return service.retry(taskId);
	}

	@GetMapping("training/{taskId}/stop")
	public RLTrainingTaskVO stop(@PathVariable String taskId) {
		return service.stop(taskId);
	}

	@PostMapping("training/{taskId}/feedback")
	public RLTrainingTaskDetailVO addFeedback(@PathVariable String taskId,
			@RequestBody RLAnalysisFeedback feedback) {
		return service.addFeedback(taskId, feedback);
	}

	@PutMapping("training/{taskId}/feedback/{feedbackId}")
	public RLTrainingTaskDetailVO updateFeedback(@PathVariable String taskId, @PathVariable String feedbackId,
			@RequestBody RLAnalysisFeedback feedback) {
		return service.updateFeedback(taskId, feedbackId, feedback);
	}

	/** 删除任务（运行中/已暂停需先停止；加载中任务协作式取消；未开始训练的任务会同时回收版本与数据文件） */
	@DeleteMapping("training/{taskId}")
	public void deleteTask(@PathVariable String taskId) {
		service.deleteTask(taskId);
		analysisService.cleanupTask(taskId);
	}
}
