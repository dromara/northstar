package org.dromara.northstar.data.jdbc;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.dromara.northstar.common.IDataSource;
import org.dromara.northstar.common.constant.DateTimeConstant;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.utils.CommonUtils;
import org.dromara.northstar.data.IMarketDataRepository;
import org.dromara.northstar.data.jdbc.entity.BarDO;
import org.dromara.northstar.gateway.IContract;
import org.springframework.dao.DataIntegrityViolationException;

import com.google.protobuf.InvalidProtocolBufferException;

import lombok.extern.slf4j.Slf4j;
import xyz.redtorch.pb.CoreField.BarField;

/**
 * 本地行情数据仓库
 * @auth KevinHuangwl
 */

@Slf4j
public class MarketDataRepoAdapter implements IMarketDataRepository{

	private MarketDataRepository delegate;
	
	public MarketDataRepoAdapter(MarketDataRepository delegate) {
		this.delegate = delegate;
	}
	
	@Override
	public void insert(Bar bar) {
		log.trace("持久化行情数据：{} {} {} {}", bar.contract().name(), bar.actionDay(), bar.actionTime(), bar.actionTimestamp());
		String unifiedSymbol = bar.contract().unifiedSymbol();
		String barInterval = bar.interval().getAlias();
		if(delegate.existsByUnifiedSymbolAndActionTimestampAndBarInterval(unifiedSymbol, bar.actionTimestamp(), barInterval)) {
			log.trace("忽略重复行情数据：{} {}", unifiedSymbol, bar.actionTimestamp());
			return;
		}
		BarDO entity = BarDO.builder()
				.unifiedSymbol(unifiedSymbol)
				.tradingDay(bar.tradingDay().format(DateTimeConstant.D_FORMAT_INT_FORMATTER))
				.actionTimestamp(bar.actionTimestamp())
				.barInterval(barInterval)
				.expiredAt(CommonUtils.localDateTimeToMills(LocalDateTime.of(bar.tradingDay(), LocalTime.of(20, 0))))
				.barData(bar.toBarField().toByteArray())
				.build();
		try {
			delegate.save(entity);
		} catch (DataIntegrityViolationException e) {
			log.trace("忽略重复行情数据：{} {}", bar.contract().unifiedSymbol(), bar.actionTimestamp());
		}
	}

	@Override
	public List<Bar> loadBars(IContract contract, LocalDate startDate, LocalDate endDate) {
		Contract model = contract.contract();
		String start = startDate.format(DateTimeConstant.D_FORMAT_INT_FORMATTER);
		String end = endDate.format(DateTimeConstant.D_FORMAT_INT_FORMATTER);
		log.debug("加载 [{}] 本地行情数据：{} -> {}", model.name(), start, end);
		try {
			return delegate.findByUnifiedSymbolAndTradingDayBetween(model.unifiedSymbol(), start, end)
					.stream()
					.map(BarDO::getBarData)
					.map(this::convertFrom)
					.filter(Objects::nonNull)
					.map(bar -> Bar.of(bar, model))
					.sorted(Comparator.comparingLong(Bar::actionTimestamp))
					.toList();
		} catch (Exception e) {
			log.error("数据加载或转换异常", e);
			return Collections.emptyList();
		}
	}
	
	private BarField convertFrom(byte[] data) {
		try {
			return BarField.parseFrom(data);
		} catch (InvalidProtocolBufferException e) {
			log.warn("", e);
			return null;
		}
	}
	
	@Override
	public List<Bar> loadDailyBars(IContract contract, LocalDate startDate, LocalDate endDate) {
		IDataSource dataServiceDelegate = contract.dataSource();
		try {
			return dataServiceDelegate.getData(contract.contract(), Interval.D1, startDate, endDate);
		} catch (Exception e) {
			log.error("{}", e.getMessage());
			return Collections.emptyList();
		}
	}
	
}
