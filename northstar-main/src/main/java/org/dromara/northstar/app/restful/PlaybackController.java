package org.dromara.northstar.app.restful;

import java.util.List;
import java.util.function.Function;

import org.dromara.northstar.app.service.ChartDataService;
import org.dromara.northstar.app.service.PlaybackService;
import org.dromara.northstar.common.constant.DateTimeConstant;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.BarVO;
import org.dromara.northstar.common.model.PlaybackStatusVO;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.review.ChartVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("northstar/playback")
public class PlaybackController {
	
	@Autowired
	private PlaybackService service;

	@Autowired
	private ChartDataService chartDataService;

	@GetMapping("start")
	public void start() {
		service.start();
	}
	
	@GetMapping("pause")
	public void pause() {
		service.pause();
	}
	
	@GetMapping("preload")
	public void preload() {
		service.preload();
	}
	
	@GetMapping("reset")
	public void reset() {
		service.reset();
	}
	
	@PutMapping("speed/{interval}")
	public void setSpeed(@PathVariable int interval) {
		service.setSpeed(interval);
	}
	
	@GetMapping("time/{timestamp}")
	public void setTime(@PathVariable long timestamp) {
		service.setTime(timestamp);
	}
	
	@GetMapping("next/{interval}")
	public void playNext(@PathVariable String interval) {
		service.playNext(Interval.fromAlias(interval));
	}
	
	@GetMapping("status")
	public PlaybackStatusVO status() {
		return service.getPlaybackStatus();
	}
	
	@GetMapping("history/{contractId}/{interval}")
	public List<BarVO> history(@PathVariable String contractId, @PathVariable String interval, Long from, Long to){
		if(to == null || from == null) {
			return service.getPreloadBars(contractId, Interval.fromAlias(interval))
					.stream()
					.map(bar -> mapToBar.apply(interval).apply(bar))
					.toList();
		}
		return service.getRangeBars(contractId, Interval.fromAlias(interval), from, to)
				.stream()
				.map(bar -> mapToBar.apply(interval).apply(bar))
				.toList();
	}

	/**
	 * 回放渠道的图表数据（K线 + 服务端重算的指标序列，与交易复盘同一口径，供前端透传渲染）。
	 * indicators 为 IndicatorSpec 的 JSON 数组字符串（来自图表偏好预设）。
	 */
	@GetMapping("chart/{contractId}/{interval}")
	public ChartVO chart(@PathVariable String contractId, @PathVariable String interval, Long from, Long to,
			String indicators){
		return chartDataService.playbackChart(contractId, Interval.fromAlias(interval), from, to,
				ChartDataService.parseSpecs(indicators));
	}

	private Function<String, Function<Bar, BarVO>> mapToBar = interval -> bar -> BarVO.builder()
			.timestamp(bar.actionTimestamp())
			.open(bar.openPrice())
			.close(bar.closePrice())
			.high(bar.highPrice())
			.low(bar.lowPrice())
			.volume(bar.volumeDelta())
			.oi(bar.openInterest())
			.tradingDay(bar.tradingDay().format(DateTimeConstant.D_FORMAT_INT_FORMATTER))
			.interval(interval)
			.build();
}
