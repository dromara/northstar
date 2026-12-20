package org.dromara.northstar.gateway.playback;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.utils.CommonUtils;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.playback.model.DataFrame;
import org.dromara.northstar.gateway.playback.model.DataFrame.TimeEntry;

/**
 * 回放数据加载器
 * 相当于回放数据的生产者
 * @auth KevinHuangwl
 */
public class PlaybackDataLoader {
	
	private final Collection<IContract> contracts;
	
	private final ExecutorService exec;
	
	public PlaybackDataLoader(Collection<IContract> contracts) {
		this.contracts = contracts;
		int concurrency = Math.max(1, Math.min(4, contracts.size()));
		this.exec = Executors.newFixedThreadPool(concurrency, CommonUtils.platformThreadFactory(getClass()));
	}
	
	public List<DataFrame<Bar>> loadData(long startTime, long endTime) throws InterruptedException {
		ConcurrentMap<TimeEntry, DataFrame<Bar>> timeDataMap = new ConcurrentHashMap<>();
		List<CompletableFuture<Void>> tasks = contracts.stream()
				.map(contract -> CompletableFuture.runAsync(() -> loadContract(contract, startTime, endTime, timeDataMap), exec))
				.toList();
		try {
			CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).get();
		} catch (ExecutionException e) {
			tasks.forEach(task -> task.cancel(true));
			if(e.getCause() instanceof RuntimeException runtimeException) {
				throw runtimeException;
			}
			if(e.getCause() instanceof Error error) {
				throw error;
			}
			throw new IllegalStateException("回放行情加载失败", e.getCause());
		} catch (InterruptedException e) {
			tasks.forEach(task -> task.cancel(true));
			throw e;
		}
		return timeDataMap.values().stream()
				.filter(frame -> !frame.items().isEmpty())
				.filter(frame -> frame.getTime().getEnd().isAfter(CommonUtils.millsToLocalDateTime(startTime)))
				.sorted(Comparator.comparing((DataFrame<Bar> frame) -> frame.getTime().getStart()))
				.toList();
	}

	private void loadContract(IContract contract, long startTime, long endTime,
			ConcurrentMap<TimeEntry, DataFrame<Bar>> timeDataMap) {
		contract.dataSource().getData(contract.contract(), Interval.M1, startTime, endTime)
				.forEach(bar -> {
					LocalDateTime start;
					LocalDateTime end;
					if(bar.contract().usingStartTimeInBarTime()) {
						start = CommonUtils.millsToLocalDateTime(bar.actionTimestamp());
						end = start.plusMinutes(1);
					} else {
						end = CommonUtils.millsToLocalDateTime(bar.actionTimestamp());
						start = end.minusMinutes(1);
					}
					TimeEntry timeEntry = TimeEntry.builder().start(start).end(end).build();
					DataFrame<Bar> frame = timeDataMap.computeIfAbsent(timeEntry, _ -> new DataFrame<>(start, end));
					frame.add(bar);
				});
	}
	
}
