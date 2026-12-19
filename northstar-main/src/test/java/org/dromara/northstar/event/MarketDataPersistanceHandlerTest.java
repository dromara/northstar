package org.dromara.northstar.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;

import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.event.NorthstarEvent;
import org.dromara.northstar.common.event.NorthstarEventType;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.data.IMarketDataRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class MarketDataPersistanceHandlerTest {

	private IMarketDataRepository repository;
	private MarketDataPersistanceHandler handler;

	@BeforeEach
	void setUp() throws Exception {
		repository = mock(IMarketDataRepository.class);
		handler = new MarketDataPersistanceHandler(repository);
		handler.afterPropertiesSet();
	}

	@AfterEach
	void tearDown() throws Exception {
		handler.destroy();
	}

	@Test
	void shouldUseBoundedPersistenceQueue() {
		ExecutorService executor = (ExecutorService) ReflectionTestUtils.getField(handler, "exec");

		assertThat(executor).isInstanceOf(ThreadPoolExecutor.class);
		assertThat(((ThreadPoolExecutor) executor).getQueue()).isNotNull();
		assertThat(((ThreadPoolExecutor) executor).getQueue().remainingCapacity()).isLessThan(Integer.MAX_VALUE);
	}

	@Test
	void shouldPersistOnlyStableCtpMinuteBarsOnce() {
		Contract contract = Contract.builder().unifiedSymbol("rb0000@SHFE@FUTURES").build();
		Bar valid = bar(contract, 1, Interval.M1, ChannelType.CTP, false);
		handler.onEvent(new NorthstarEvent(NorthstarEventType.BAR, valid));
		handler.onEvent(new NorthstarEvent(NorthstarEventType.BAR, valid));
		handler.onEvent(new NorthstarEvent(NorthstarEventType.BAR,
				bar(contract, 2, Interval.M1, ChannelType.CTP, true)));
		handler.onEvent(new NorthstarEvent(NorthstarEventType.BAR,
				bar(contract, 3, Interval.M1, ChannelType.SIM, false)));
		handler.onEvent(new NorthstarEvent(NorthstarEventType.BAR,
				bar(contract, 4, Interval.M5, ChannelType.CTP, false)));
		handler.onEvent(new NorthstarEvent(NorthstarEventType.TICK, valid));

		verify(repository, timeout(1000)).insert(valid);
		verifyNoMoreInteractions(repository);
	}

	private static Bar bar(Contract contract, long timestamp, Interval interval, ChannelType channel, boolean unstable) {
		return Bar.builder()
				.contract(contract)
				.actionTimestamp(timestamp)
				.interval(interval)
				.channelType(channel)
				.unstable(unstable)
				.build();
	}
}
