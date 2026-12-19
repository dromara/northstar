package org.dromara.northstar.app.restful.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.NullNode;

final class McpTestClient {

	private static final JsonMapper JSON = JsonMapper.builder()
			.disable(tools.jackson.databind.cfg.EnumFeature.WRITE_ENUMS_USING_TO_STRING)
			.build();
	private static final String PROTOCOL_VERSION = "2025-11-25";
	private final MockMvc mvc;
	private final String token;
	private final AtomicLong ids = new AtomicLong();
	private String sessionId;

	McpTestClient(MockMvc mvc, String token) {
		this.mvc = mvc;
		this.token = token;
	}

	McpTestClient initialize() throws Exception {
		Map<String, Object> params = new LinkedHashMap<>();
		params.put("protocolVersion", PROTOCOL_VERSION);
		params.put("capabilities", Map.of());
		params.put("clientInfo", Map.of("name", "northstar-mcp-e2e", "version", "1.0"));
		MvcResult result = request("initialize", params, 200);
		sessionId = result.getResponse().getHeader("MCP-Session-Id");
		request("notifications/initialized", null, 202);
		return this;
	}

	JsonNode tools() throws Exception {
		JsonNode root = readBody(request("tools/list", Map.of(), 200));
		return root.path("result").path("tools");
	}

	JsonNode callTool(String name, Map<String, Object> arguments) throws Exception {
		Map<String, Object> params = new LinkedHashMap<>();
		params.put("name", name);
		params.put("arguments", arguments);
		JsonNode root = readBody(request("tools/call", params, 200));
		assertThat(root.path("error").isMissingNode()).as(root.toString()).isTrue();
		return root.path("result");
	}

	JsonNode callSuccess(String name, Map<String, Object> arguments) throws Exception {
		JsonNode result = callTool(name, arguments);
		assertThat(result.path("isError").asBoolean()).as(result.toString()).isFalse();
		return result.path("structuredContent");
	}

	private MvcResult request(String method, Object params, int expectedStatus) throws Exception {
		Map<String, Object> message = new LinkedHashMap<>();
		message.put("jsonrpc", "2.0");
		if (!method.startsWith("notifications/")) {
			message.put("id", ids.incrementAndGet());
		}
		message.put("method", method);
		if (params != null) {
			message.put("params", params);
		}
		var builder = post("/mcp")
				.contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.content(JSON.writeValueAsString(message));
		if (sessionId != null) {
			builder.header("MCP-Session-Id", sessionId);
			builder.header("MCP-Protocol-Version", PROTOCOL_VERSION);
		}
		MvcResult result = mvc.perform(builder).andExpect(status().is(expectedStatus)).andReturn();
		if (result.getRequest().isAsyncStarted()) {
			result = mvc.perform(asyncDispatch(result)).andExpect(status().is(expectedStatus)).andReturn();
		}
		return result;
	}

	static JsonNode readBody(MvcResult result) throws Exception {
		String body = result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
		if (body.isBlank()) {
			return NullNode.getInstance();
		}
		if (!body.contains("data:")) {
			return JSON.readTree(body);
		}
		Exception lastError = null;
		for (String event : body.split("(?:\\r?\\n){2}")) {
			StringBuilder data = new StringBuilder();
			for (String line : event.split("\\r?\\n")) {
				if (line.startsWith("data:")) {
					if (!data.isEmpty()) {
						data.append('\n');
					}
					data.append(line.substring(5).trim());
				}
			}
			if (data.isEmpty()) {
				continue;
			}
			try {
				JsonNode candidate = JSON.readTree(data.toString());
				if (candidate.has("result") || candidate.has("error")) {
					return candidate;
				}
			} catch (Exception error) {
				lastError = error;
			}
		}
		if (lastError != null) {
			throw new IllegalStateException("响应中未找到完整 JSON-RPC 事件", lastError);
		}
		return NullNode.getInstance();
	}
}
