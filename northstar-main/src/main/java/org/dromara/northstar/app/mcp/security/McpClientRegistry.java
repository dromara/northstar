package org.dromara.northstar.app.mcp.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.config.McpProperties;
import org.springframework.util.StringUtils;

import com.alibaba.fastjson2.JSON;

@McpComponent
public class McpClientRegistry {

	private static final Pattern CLIENT_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{1,63}");
	private final List<RegisteredClient> clients;

	public McpClientRegistry(McpProperties properties) {
		String json = properties.getClientsJson();
		try {
			List<ClientDefinition> definitions = JSON.parseArray(json, ClientDefinition.class);
			if (definitions == null || definitions.isEmpty()) {
				throw new IllegalStateException("MCP 已启用，但 NS_MCP_CLIENTS_JSON 未配置有效客户端");
			}
			Set<String> clientIds = new HashSet<>();
			List<byte[]> tokenHashes = new ArrayList<>();
			List<RegisteredClient> registered = new ArrayList<>();
			for (ClientDefinition definition : definitions) {
				validate(definition);
				if (!clientIds.add(definition.clientId())) {
					throw new IllegalStateException("MCP clientId 重复: " + definition.clientId());
				}
				byte[] hash = sha256(definition.token());
				if (tokenHashes.stream().anyMatch(existing -> MessageDigest.isEqual(existing, hash))) {
					throw new IllegalStateException("MCP token 不允许在客户端之间重复");
				}
				tokenHashes.add(hash);
				Set<McpScope> scopes = definition.scopes().stream().map(McpScope::fromValue)
						.collect(Collectors.toUnmodifiableSet());
				registered.add(new RegisteredClient(definition.clientId(), hash, scopes));
			}
			clients = List.copyOf(registered);
		} finally {
			properties.setClientsJson("[]");
		}
	}

	public int clientCount() {
		return clients.size();
	}

	public Optional<McpPrincipal> authenticate(String authorization) {
		if (!StringUtils.hasText(authorization)) {
			return Optional.empty();
		}
		String value = authorization.trim();
		if (!value.regionMatches(true, 0, "Bearer ", 0, 7)) {
			return Optional.empty();
		}
		String token = value.substring(7).trim();
		if (token.isEmpty()) {
			return Optional.empty();
		}
		byte[] candidate = sha256(token);
		McpPrincipal matched = null;
		for (RegisteredClient client : clients) {
			if (MessageDigest.isEqual(candidate, client.tokenHash())) {
				matched = new McpPrincipal(client.clientId(), client.scopes(), "");
			}
		}
		return Optional.ofNullable(matched);
	}

	private void validate(ClientDefinition definition) {
		if (definition == null || !StringUtils.hasText(definition.clientId()) || !CLIENT_ID.matcher(definition.clientId()).matches()) {
			throw new IllegalStateException("MCP clientId 格式不合法");
		}
		if (!StringUtils.hasText(definition.token())
				|| definition.token().getBytes(StandardCharsets.UTF_8).length < 32) {
			throw new IllegalStateException("MCP token 至少需要 32 字节: " + definition.clientId());
		}
		if (definition.scopes() == null || definition.scopes().isEmpty()) {
			throw new IllegalStateException("MCP 客户端至少需要一个 scope: " + definition.clientId());
		}
	}

	private static byte[] sha256(String value) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	public record ClientDefinition(String clientId, String token, List<String> scopes) {
	}

	private record RegisteredClient(String clientId, byte[] tokenHash, Set<McpScope> scopes) {
	}
}
