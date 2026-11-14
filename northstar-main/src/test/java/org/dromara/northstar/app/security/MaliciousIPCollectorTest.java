package org.dromara.northstar.app.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import jakarta.servlet.http.HttpServletRequest;

class MaliciousIPCollectorTest {

	private MaliciousIPCollector collector = new MaliciousIPCollector();

	private HttpServletRequest reqFrom(String ip) {
		HttpServletRequest req = mock(HttpServletRequest.class);
		when(req.getRemoteAddr()).thenReturn(ip);
		when(req.getRequestURI()).thenReturn("/some-missing-resource");
		return req;
	}

	@Test
	void shouldBlockAfterTenNotFoundRequestsFromSameIP() {
		HttpServletRequest req = reqFrom("10.0.0.8");
		for (int i = 0; i < 10; i++) {
			collector.log(req);
			if (i < 9) {
				assertThat(collector.shouldBlock(req)).isFalse();
			}
		}
		assertThat(collector.shouldBlock(req)).isTrue();
	}

	@Test
	void shouldNotBlockOtherIPs() {
		HttpServletRequest attacker = reqFrom("10.0.0.8");
		for (int i = 0; i < 10; i++) {
			collector.log(attacker);
		}
		assertThat(collector.shouldBlock(reqFrom("10.0.0.9"))).isFalse();
	}

	@Test
	void shouldNeverBlockLoopbackIPv4() {
		HttpServletRequest req = reqFrom("127.0.0.1");
		for (int i = 0; i < 20; i++) {
			collector.log(req);
		}
		assertThat(collector.shouldBlock(req)).isFalse();
	}

	@Test
	void shouldNeverBlockLoopbackIPv6() {
		HttpServletRequest req = reqFrom("0:0:0:0:0:0:0:1");
		for (int i = 0; i < 20; i++) {
			collector.log(req);
		}
		assertThat(collector.shouldBlock(req)).isFalse();
	}
}
