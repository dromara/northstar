package org.dromara.northstar.app.mcp.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.config.McpProperties;
import org.dromara.northstar.app.mcp.support.McpErrorCode;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.util.StringUtils;

import tools.jackson.databind.json.JsonMapper;

@McpComponent
public class McpConfirmationService {

	private final Map<String, Confirmation> confirmations = new ConcurrentHashMap<>();
	private final SecureRandom secureRandom = new SecureRandom();
	private final McpProperties properties;
	private final JsonMapper jsonMapper;
	private final LongSupplier clock;

	@Autowired
	public McpConfirmationService(McpProperties properties, @Qualifier("mcpServerJsonMapper") JsonMapper jsonMapper) {
		this(properties, jsonMapper, System::currentTimeMillis);
	}

	McpConfirmationService(McpProperties properties, JsonMapper jsonMapper, LongSupplier clock) {
		this.properties = properties;
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	public String issue(McpPrincipal principal, String tool, Object arguments) {
		cleanup();
		if (confirmations.size() >= 10000) {
			throw new McpToolException(McpErrorCode.RATE_LIMITED, "待确认操作过多，请稍后重试");
		}
		byte[] random = new byte[32];
		secureRandom.nextBytes(random);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
		Confirmation confirmation = new Confirmation(principal.clientId(), tool, fingerprint(arguments),
				clock.getAsLong() + properties.getConfirmationTtl().toMillis());
		confirmations.put(token, confirmation);
		return token;
	}

	public void consume(McpPrincipal principal, String tool, Object arguments, String token) {
		if (!StringUtils.hasText(token)) {
			throw new McpToolException(McpErrorCode.CONFIRMATION_REQUIRED, "该操作需要 confirmationToken");
		}
		Confirmation confirmation = confirmations.get(token);
		long now = clock.getAsLong();
		if (confirmation == null || confirmation.expiresAt() <= now
				|| !confirmation.clientId().equals(principal.clientId()) || !confirmation.tool().equals(tool)
				|| !confirmation.fingerprint().equals(fingerprint(arguments))) {
			throw new McpToolException(McpErrorCode.CONFIRMATION_REQUIRED, "confirmationToken 无效、过期或与操作不匹配");
		}
		if (!confirmations.remove(token, confirmation)) {
			throw new McpToolException(McpErrorCode.CONFIRMATION_REQUIRED, "confirmationToken 已被使用");
		}
	}

	private String fingerprint(Object arguments) {
		try {
			byte[] json = jsonMapper.writeValueAsBytes(arguments);
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private void cleanup() {
		long now = clock.getAsLong();
		confirmations.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
	}

	private record Confirmation(String clientId, String tool, String fingerprint, long expiresAt) {
	}
}
