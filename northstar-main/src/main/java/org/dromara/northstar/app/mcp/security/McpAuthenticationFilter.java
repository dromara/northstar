package org.dromara.northstar.app.mcp.security;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.config.McpProperties;
import org.dromara.northstar.app.mcp.support.McpAuditLogger;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

@McpComponent
public class McpAuthenticationFilter extends OncePerRequestFilter {

	public static final String PRINCIPAL_ATTRIBUTE = McpAuthenticationFilter.class.getName() + ".principal";
	private final McpClientRegistry clientRegistry;
	private final McpRateLimiter rateLimiter;
	private final McpProperties properties;
	private final McpAuditLogger auditLogger;

	public McpAuthenticationFilter(McpClientRegistry clientRegistry, McpRateLimiter rateLimiter,
			McpProperties properties, McpAuditLogger auditLogger) {
		this.clientRegistry = clientRegistry;
		this.rateLimiter = rateLimiter;
		this.properties = properties;
		this.auditLogger = auditLogger;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String requestId = UUID.randomUUID().toString();
		response.setHeader("MCP-Request-Id", requestId);
		if (request.getContentLengthLong() > properties.getMaxRequestBodyBytes()) {
			reject(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "PAYLOAD_TOO_LARGE", "请求体超过限制", requestId);
			return;
		}
		String remoteAddress = request.getRemoteAddr();
		if (!properties.getAllowedIps().contains(remoteAddress)) {
			if (tryAcquireAuthenticationFailure(remoteAddress)) {
				auditLogger.authenticationFailure(remoteAddress, "IP_NOT_ALLOWED", requestId);
			}
			reject(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "来源地址未获授权", requestId);
			return;
		}
		String origin = request.getHeader(HttpHeaders.ORIGIN);
		if (StringUtils.hasText(origin) && !properties.getAllowedOrigins().contains(origin)) {
			if (tryAcquireAuthenticationFailure(remoteAddress)) {
				auditLogger.authenticationFailure(remoteAddress, "ORIGIN_NOT_ALLOWED", requestId);
			}
			reject(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "Origin 未获授权", requestId);
			return;
		}
		var authenticated = clientRegistry.authenticate(request.getHeader(HttpHeaders.AUTHORIZATION));
		if (authenticated.isEmpty()) {
			boolean allowed = tryAcquireAuthenticationFailure(remoteAddress);
			if (allowed) {
				auditLogger.authenticationFailure(remoteAddress, "INVALID_CREDENTIALS", requestId);
			}
			if (!allowed) {
				reject(response, 429, "RATE_LIMITED", "认证失败过于频繁", requestId);
			} else {
				response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
				reject(response, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHENTICATED", "MCP 认证失败", requestId);
			}
			return;
		}
		McpPrincipal principal = authenticated.get().withRequestId(requestId);
		if (!rateLimiter.tryAcquire("request:" + principal.clientId() + ":" + remoteAddress,
				properties.getMaxRequestsPerMinute())) {
			reject(response, 429, "RATE_LIMITED", "请求过于频繁", requestId);
			return;
		}
		request.setAttribute(PRINCIPAL_ATTRIBUTE, principal);
		try {
			chain.doFilter(new LimitedBodyRequest(request, properties.getMaxRequestBodyBytes()), response);
		} catch (IOException | ServletException | RuntimeException e) {
			if (hasSizeLimitCause(e) && !response.isCommitted()) {
				reject(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "PAYLOAD_TOO_LARGE", "请求体超过限制",
						requestId);
				return;
			}
			throw e;
		}
	}

	private boolean tryAcquireAuthenticationFailure(String remoteAddress) {
		return rateLimiter.tryAcquire("auth:" + remoteAddress,
				Math.max(1, properties.getMaxRequestsPerMinute() / 12));
	}

	private boolean hasSizeLimitCause(Throwable error) {
		Throwable current = error;
		while (current != null) {
			if (current instanceof McpRequestTooLargeException) {
				return true;
			}
			current = current.getCause();
		}
		return false;
	}

	private void reject(HttpServletResponse response, int status, String code, String message, String requestId)
			throws IOException {
		response.setStatus(status);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message
				+ "\",\"requestId\":\"" + requestId + "\"}");
	}

	private static final class LimitedBodyRequest extends HttpServletRequestWrapper {
		private final int maxBytes;

		private LimitedBodyRequest(HttpServletRequest request, int maxBytes) {
			super(request);
			this.maxBytes = maxBytes;
		}

		@Override
		public ServletInputStream getInputStream() throws IOException {
			ServletInputStream delegate = super.getInputStream();
			return new ServletInputStream() {
				private int count;

				@Override
				public int read() throws IOException {
					int value = delegate.read();
					if (value != -1) {
						increment();
					}
					return value;
				}

				@Override
				public int read(byte[] bytes, int offset, int length) throws IOException {
					int read = delegate.read(bytes, offset, length);
					if (read > 0) {
						increment(read);
					}
					return read;
				}

				private void increment() throws IOException {
					increment(1);
				}

				private void increment(int amount) throws IOException {
					count += amount;
					if (count > maxBytes) {
						throw new McpRequestTooLargeException();
					}
				}

				@Override
				public boolean isFinished() {
					return delegate.isFinished();
				}

				@Override
				public boolean isReady() {
					return delegate.isReady();
				}

				@Override
				public void setReadListener(ReadListener listener) {
					delegate.setReadListener(listener);
				}
			};
		}

		@Override
		public BufferedReader getReader() throws IOException {
			return new BufferedReader(new InputStreamReader(getInputStream(), getCharacterEncoding() == null
					? StandardCharsets.UTF_8 : java.nio.charset.Charset.forName(getCharacterEncoding())));
		}
	}
}
