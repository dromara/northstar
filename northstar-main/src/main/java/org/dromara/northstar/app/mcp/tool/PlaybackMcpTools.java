package org.dromara.northstar.app.mcp.tool;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.service.PlaybackService;
import org.dromara.northstar.common.constant.Interval;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class PlaybackMcpTools {

	private final PlaybackService playbackService;
	private final McpToolExecutor executor;

	public PlaybackMcpTools(PlaybackService playbackService, McpToolExecutor executor) {
		this.playbackService = playbackService;
		this.executor = executor;
	}

	@McpTool(name = "northstar_playback_status", description = "查询历史回放状态",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult status(McpSyncRequestContext context) {
		return executor.execute(context, "northstar_playback_status", McpScope.READ, "PLAYBACK",
				playbackService::getPlaybackStatus);
	}

	@McpTool(name = "northstar_playback_start", description = "开始或继续历史回放",
			annotations = @McpTool.McpAnnotations(idempotentHint = true))
	public CallToolResult start(McpSyncRequestContext context) {
		return control(context, "northstar_playback_start", () -> playbackService.start());
	}

	@McpTool(name = "northstar_playback_pause", description = "暂停历史回放",
			annotations = @McpTool.McpAnnotations(idempotentHint = true))
	public CallToolResult pause(McpSyncRequestContext context) {
		return control(context, "northstar_playback_pause", () -> playbackService.pause());
	}

	@McpTool(name = "northstar_playback_preload", description = "预加载回放数据",
			annotations = @McpTool.McpAnnotations(openWorldHint = true))
	public CallToolResult preload(McpSyncRequestContext context) {
		return control(context, "northstar_playback_preload", () -> playbackService.preload());
	}

	@McpTool(name = "northstar_playback_reset", description = "重置回放及全部回测模组",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult reset(McpSyncRequestContext context) {
		return control(context, "northstar_playback_reset", () -> playbackService.reset());
	}

	@McpTool(name = "northstar_playback_set_speed", description = "设置回放间隔毫秒数，0 表示最快",
			annotations = @McpTool.McpAnnotations(idempotentHint = true))
	public CallToolResult speed(McpSyncRequestContext context,
			@McpToolParam(description = "回放间隔毫秒数，非负整数") Integer interval) {
		return executor.execute(context, "northstar_playback_set_speed", McpScope.WRITE, "PLAYBACK", () -> {
			if (interval == null || interval < 0) {
				throw McpToolException.invalidArgument("interval 必须是非负整数");
			}
			playbackService.setSpeed(interval);
			return null;
		});
	}

	@McpTool(name = "northstar_playback_set_time", description = "设置回放运行时间",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult time(McpSyncRequestContext context,
			@McpToolParam(description = "目标时间 epoch 毫秒") Long timestamp) {
		return executor.execute(context, "northstar_playback_set_time", McpScope.WRITE, "PLAYBACK", () -> {
			if (timestamp == null || timestamp <= 0) {
				throw McpToolException.invalidArgument("timestamp 必须为正数");
			}
			playbackService.setTime(timestamp);
			return null;
		});
	}

	@McpTool(name = "northstar_playback_next", description = "按指定周期前进到下一根 K 线",
			annotations = @McpTool.McpAnnotations(openWorldHint = false))
	public CallToolResult next(McpSyncRequestContext context,
			@McpToolParam(description = "周期别名，如 1m、15m、1h、1d") String interval) {
		return executor.execute(context, "northstar_playback_next", McpScope.WRITE, "PLAYBACK", () -> {
			if (interval == null || interval.isBlank()) {
				throw McpToolException.invalidArgument("interval 不能为空");
			}
			playbackService.playNext(Interval.fromAlias(interval));
			return null;
		});
	}

	private CallToolResult control(McpSyncRequestContext context, String tool, Runnable action) {
		return executor.execute(context, tool, McpScope.WRITE, "PLAYBACK", () -> {
			action.run();
			return null;
		});
	}
}
