package org.dromara.northstar.app.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.concurrent.TimeUnit;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.data.IMarketDataRepository;
import org.dromara.northstar.event.KlineDispatcher;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MarketDataServiceTest {

	private static final String CONTRACT_ID = "rb0000@SHFE@FUTURES@CTP";

	@Mock
	private MarketCenter marketCenter;
	@Mock
	private KlineDispatcher klineDispatcher;
	@Mock
	private IMarketDataRepository marketDataRepo;
	@InjectMocks
	private MarketDataService service;

	@Test
	void shouldRejectExcessiveRangeBeforeCallingDataSource() {
		long to = System.currentTimeMillis();
		long from = to - TimeUnit.DAYS.toMillis(3650);

		assertThatThrownBy(() -> service.getRangeBars(CONTRACT_ID, Interval.M1, from, to))
				.isInstanceOf(IllegalArgumentException.class);

		verifyNoInteractions(marketCenter, marketDataRepo);
	}
}
