package org.dromara.northstar.app.mcp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dromara.northstar.app.mcp.config.McpProperties;
import org.dromara.northstar.app.mcp.support.McpAuditLogger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;

class McpAuthenticationFilterTest {

	private static final String TOKEN = "0123456789abcdef0123456789abcdef";
	private McpProperties properties;
	private McpAuthenticationFilter filter;
	private McpAuditLogger auditLogger;

	@BeforeEach
	void setUp() {
		properties = new McpProperties();
		properties.setClientsJson("[{\"clientId\":\"agent\",\"token\":\"" + TOKEN
				+ "\",\"scopes\":[\"read\"]}]");
		properties.setMaxRequestBodyBytes(16);
		auditLogger = mock(McpAuditLogger.class);
		filter = new McpAuthenticationFilter(new McpClientRegistry(properties), new McpRateLimiter(), properties,
				auditLogger);
	}

	@Test
	void validRequestPassesPrincipalToChain() throws Exception {
		MockHttpServletRequest request = request();
		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicBoolean invoked = new AtomicBoolean();
		FilterChain chain = (req, res) -> {
			invoked.set(true);
			assertThat(req.getAttribute(McpAuthenticationFilter.PRINCIPAL_ATTRIBUTE))
					.isInstanceOf(McpPrincipal.class);
		};
		filter.doFilter(request, response, chain);
		assertThat(invoked).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(response.getHeader("MCP-Request-Id")).isNotBlank();
	}

	@Test
	void rejectsInvalidCredentialsOriginAndAddress() throws Exception {
		MockHttpServletRequest noToken = request();
		noToken.removeHeader(HttpHeaders.AUTHORIZATION);
		MockHttpServletResponse unauthorized = new MockHttpServletResponse();
		filter.doFilter(noToken, unauthorized, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));
		assertThat(unauthorized.getStatus()).isEqualTo(401);
		assertThat(unauthorized.getContentAsString()).doesNotContain(TOKEN);

		MockHttpServletRequest badOrigin = request();
		badOrigin.addHeader(HttpHeaders.ORIGIN, "https://malicious.example");
		MockHttpServletResponse forbidden = new MockHttpServletResponse();
		filter.doFilter(badOrigin, forbidden, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));
		assertThat(forbidden.getStatus()).isEqualTo(403);

		MockHttpServletRequest badAddress = request();
		badAddress.setRemoteAddr("192.0.2.1");
		MockHttpServletResponse addressResponse = new MockHttpServletResponse();
		filter.doFilter(badAddress, addressResponse, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));
		assertThat(addressResponse.getStatus()).isEqualTo(403);
	}

	@Test
	void enforcesDeclaredAndStreamedBodyLimits() throws Exception {
		MockHttpServletRequest declared = request();
		declared.setContent(new byte[17]);
		MockHttpServletResponse declaredResponse = new MockHttpServletResponse();
		filter.doFilter(declared, declaredResponse, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));
		assertThat(declaredResponse.getStatus()).isEqualTo(413);

		MockHttpServletRequest streamed = new MockHttpServletRequest("POST", "/mcp") {
			@Override
			public long getContentLengthLong() {
				return -1;
			}
		};
		streamed.setRemoteAddr("127.0.0.1");
		streamed.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
		streamed.setContent(new byte[17]);
		MockHttpServletResponse streamedResponse = new MockHttpServletResponse();
		filter.doFilter(streamed, streamedResponse, (req, res) -> req.getInputStream().readAllBytes());
		assertThat(streamedResponse.getStatus()).isEqualTo(413);
	}

	@Test
	void rateLimitsInvalidCredentialAuditLogs() throws Exception {
		properties.setMaxRequestsPerMinute(12);
		MockHttpServletRequest first = request();
		first.removeHeader(HttpHeaders.AUTHORIZATION);
		MockHttpServletRequest second = request();
		second.removeHeader(HttpHeaders.AUTHORIZATION);
		MockHttpServletResponse firstResponse = new MockHttpServletResponse();
		MockHttpServletResponse secondResponse = new MockHttpServletResponse();

		filter.doFilter(first, firstResponse, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));
		filter.doFilter(second, secondResponse, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));

		assertThat(firstResponse.getStatus()).isEqualTo(401);
		assertThat(secondResponse.getStatus()).isEqualTo(429);
		verify(auditLogger).authenticationFailure(eq("127.0.0.1"), eq("INVALID_CREDENTIALS"), anyString());
	}

	@Test
	void rateLimitsRejectedAddressAuditLogs() throws Exception {
		properties.setMaxRequestsPerMinute(12);
		MockHttpServletRequest first = request();
		first.setRemoteAddr("192.0.2.1");
		MockHttpServletRequest second = request();
		second.setRemoteAddr("192.0.2.1");
		MockHttpServletResponse firstResponse = new MockHttpServletResponse();
		MockHttpServletResponse secondResponse = new MockHttpServletResponse();

		filter.doFilter(first, firstResponse, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));
		filter.doFilter(second, secondResponse, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));

		assertThat(firstResponse.getStatus()).isEqualTo(403);
		assertThat(secondResponse.getStatus()).isEqualTo(403);
		verify(auditLogger).authenticationFailure(eq("192.0.2.1"), eq("IP_NOT_ALLOWED"), anyString());
	}

	@Test
	void rateLimitsRepeatedRequests() throws Exception {
		properties.setMaxRequestsPerMinute(1);
		properties.setClientsJson("[{\"clientId\":\"agent\",\"token\":\"" + TOKEN
				+ "\",\"scopes\":[\"read\"]}]");
		filter = new McpAuthenticationFilter(new McpClientRegistry(properties), new McpRateLimiter(), properties,
				mock(McpAuditLogger.class));
		MockHttpServletResponse first = new MockHttpServletResponse();
		filter.doFilter(request(), first, (req, res) -> {
		});
		MockHttpServletResponse second = new MockHttpServletResponse();
		filter.doFilter(request(), second, (req, res) -> org.assertj.core.api.Assertions.fail("不应进入下游"));
		assertThat(second.getStatus()).isEqualTo(429);
	}

	private MockHttpServletRequest request() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/mcp");
		request.setRemoteAddr("127.0.0.1");
		request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
		request.setContent("{}".getBytes(StandardCharsets.UTF_8));
		return request;
	}
}
