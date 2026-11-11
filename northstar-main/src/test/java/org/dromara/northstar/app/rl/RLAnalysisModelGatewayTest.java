package org.dromara.northstar.app.rl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.HashMap;
import java.util.Map;

import org.dromara.northstar.common.model.rl.RLAnalysisModelCatalogVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

@ExtendWith(MockitoExtension.class)
class RLAnalysisModelGatewayTest {

	@Mock
	RestClient.Builder builder;
	@Mock
	RestClient client;
	@Mock
	RestClient.RequestHeadersUriSpec request;
	@Mock
	RestClient.ResponseSpec response;

	Map<String, String> environment;
	RLAnalysisModelGateway gateway;

	@BeforeEach
	void setUp() {
		environment = new HashMap<>();
		gateway = new RLAnalysisModelGateway(builder, environment::get);
	}

	@Test
	void capabilityOnlyExposesProvidersWithKeys() {
		environment.put("KIMI_API_KEY", "secret");
		environment.put("KIMI_MODEL", "kimi-custom");
		environment.put("OPENAI_API_KEY", "  ");
		environment.put("NS_RL_AI_PROVIDER", "DEEPSEEK");

		var capability = gateway.capability();

		assertEquals(1, capability.getProviders().size());
		assertEquals("KIMI", capability.getProviders().get(0).getProvider());
		assertEquals("kimi-custom", capability.getProviders().get(0).getConfiguredModel());
		assertEquals("KIMI", capability.getDefaultProvider(), "默认平台无 Key 时回退到首个可用平台");
	}

	@Test
	void emptyCapabilityDoesNotMakeExternalRequest() {
		var capability = gateway.capability();

		assertTrue(capability.getProviders().isEmpty());
		assertNull(capability.getDefaultProvider());
		verifyNoInteractions(builder);
		assertThrows(IllegalArgumentException.class, () -> gateway.listModels("KIMI"));
	}

	@Test
	void modelCatalogIncludesConfiguredModel() {
		environment.put("KIMI_API_KEY", "secret");
		environment.put("KIMI_MODEL", "kimi-custom");
		when(builder.requestFactory(any())).thenReturn(builder);
		when(builder.build()).thenReturn(client);
		when(client.get()).thenReturn(request);
		when(request.uri(anyString())).thenReturn(request);
		when(request.header(eq(HttpHeaders.AUTHORIZATION), anyString())).thenReturn(request);
		when(request.retrieve()).thenReturn(response);
		when(response.body(String.class)).thenReturn("""
				{"data":[{"id":"kimi-latest"},{"id":"kimi-custom"}]}
				""");

		RLAnalysisModelCatalogVO catalog = gateway.listModels("kimi");

		assertFalse(catalog.isFallback());
		assertEquals(java.util.List.of("kimi-custom", "kimi-latest"), catalog.getModels());
	}

	@Test
	void modelCatalogFailureFallsBackToConfiguredModel() {
		environment.put("DEEPSEEK_API_KEY", "secret");
		environment.put("DEEPSEEK_MODEL", "deepseek-custom");
		when(builder.requestFactory(any())).thenReturn(builder);
		when(builder.build()).thenReturn(client);
		when(client.get()).thenReturn(request);
		when(request.uri(anyString())).thenReturn(request);
		when(request.header(anyString(), anyString())).thenReturn(request);
		when(request.retrieve()).thenThrow(new IllegalStateException("offline"));

		RLAnalysisModelCatalogVO catalog = gateway.listModels("DEEPSEEK");

		assertTrue(catalog.isFallback());
		assertEquals(java.util.List.of("deepseek-custom"), catalog.getModels());
		assertNotNull(catalog.getWarning());
	}
}
