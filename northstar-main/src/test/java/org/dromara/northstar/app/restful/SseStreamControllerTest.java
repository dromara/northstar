package org.dromara.northstar.app.restful;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.dromara.northstar.account.GatewayManager;
import org.dromara.northstar.common.constant.ConnectionState;
import org.dromara.northstar.common.model.GatewayDescription;
import org.dromara.northstar.common.model.GatewayVO;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.data.IGatewayRepository;
import org.dromara.northstar.support.utils.EventEmitterHolder;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter.SseEventBuilder;

class SseStreamControllerTest {

	@Test
	void testSendGatewayStatusWithError() {
		EventEmitterHolder holder = mock(EventEmitterHolder.class);
		GatewayManager gatewayMgr = mock(GatewayManager.class);
		IGatewayRepository gatewayRepo = mock(IGatewayRepository.class);
		SseStreamController controller = new SseStreamController();
		controller.holder = holder;
		controller.gatewayMgr = gatewayMgr;
		controller.gatewayRepo = gatewayRepo;
		GatewayDescription description = GatewayDescription.builder().gatewayId("broken").build();
		when(gatewayRepo.findAll()).thenReturn(List.of(description));
		when(gatewayMgr.get(Identifier.of("broken"))).thenReturn(null);

		controller.sendGatewayStatus();

		ArgumentCaptor<SseEventBuilder> eventCaptor = ArgumentCaptor.forClass(SseEventBuilder.class);
		verify(holder).send(eventCaptor.capture());
		Object payload = eventCaptor.getValue().build().stream()
				.map(DataWithMediaType::getData)
				.filter(List.class::isInstance)
				.findFirst()
				.orElseThrow();
		assertThat((List<?>) payload).singleElement().isInstanceOfSatisfying(GatewayVO.class, gateway -> {
			assertThat(gateway.isErrorFlag()).isTrue();
			assertThat(gateway.getConnection()).isEqualTo(ConnectionState.DISCONNECTED);
			assertThat(gateway.getDescription()).isEqualTo(description);
		});
	}
}
