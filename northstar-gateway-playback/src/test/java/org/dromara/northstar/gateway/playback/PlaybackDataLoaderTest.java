package org.dromara.northstar.gateway.playback;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.dromara.northstar.common.IDataSource;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.playback.model.DataFrame;
import org.junit.jupiter.api.Test;

class PlaybackDataLoaderTest {

	@Test
	void shouldPropagateContractFailureInsteadOfWaitingForever() throws Exception {
		IDataSource dataSource = mock(IDataSource.class);
		IContract contract = mock(IContract.class);
		Contract contractModel = Contract.builder()
				.contractId("rb0000@SHFE@FUTURES@PLAYBACK")
				.unifiedSymbol("rb0000@SHFE@FUTURES")
				.build();
		when(contract.contract()).thenReturn(contractModel);
		when(contract.dataSource()).thenReturn(dataSource);
		when(dataSource.getData(eq(contractModel), eq(Interval.M1), anyLong(), anyLong()))
				.thenThrow(new IllegalStateException("模拟行情加载失败"));
		PlaybackDataLoader loader = new PlaybackDataLoader(List.of(contract));
		ExecutorService caller = Executors.newSingleThreadExecutor();
		Future<?> result = caller.submit(() -> {
			try {
				loader.loadData(0, 60_000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(e);
			}
		});

		try {
			assertThatThrownBy(() -> result.get(1, TimeUnit.SECONDS))
					.isInstanceOf(ExecutionException.class)
					.hasRootCauseInstanceOf(IllegalStateException.class)
					.hasRootCauseMessage("模拟行情加载失败");
		} finally {
			result.cancel(true);
			caller.shutdownNow();
		}
	}

	@Test
	void shouldExcludeFramesAlreadyConsumedAtWindowStart() throws Exception {
		for (boolean usingStartTime : new boolean[] { false, true }) {
			IDataSource dataSource = mock(IDataSource.class);
			IContract contract = mock(IContract.class);
			Contract contractModel = Contract.builder()
					.contractId("rb0000@SHFE@FUTURES@PLAYBACK")
					.unifiedSymbol("rb0000@SHFE@FUTURES")
					.usingStartTimeInBarTime(usingStartTime)
					.build();
			long cursor = 1725238860000L;
			Bar processed = Bar.builder()
					.contract(contractModel)
					.actionTimestamp(usingStartTime ? cursor - 60_000 : cursor)
					.build();
			Bar next = Bar.builder()
					.contract(contractModel)
					.actionTimestamp(usingStartTime ? cursor : cursor + 60_000)
					.build();
			when(contract.contract()).thenReturn(contractModel);
			when(contract.dataSource()).thenReturn(dataSource);
			when(dataSource.getData(eq(contractModel), eq(Interval.M1), anyLong(), anyLong()))
					.thenReturn(List.of(processed, next));
			PlaybackDataLoader loader = new PlaybackDataLoader(List.of(contract));

			List<DataFrame<Bar>> frames = loader.loadData(cursor, cursor + 86_400_000);

			assertThat(frames).as("usingStartTimeInBarTime=%s", usingStartTime).hasSize(1);
			assertThat(frames.get(0).items()).containsExactly(next);
		}
	}
}
