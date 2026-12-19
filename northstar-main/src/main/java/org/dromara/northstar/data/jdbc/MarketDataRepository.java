package org.dromara.northstar.data.jdbc;

import java.util.List;

import org.dromara.northstar.data.jdbc.entity.BarDO;
import org.springframework.data.repository.CrudRepository;

public interface MarketDataRepository extends CrudRepository<BarDO, Integer> {

	List<BarDO> findByUnifiedSymbolAndTradingDay(String unifiedSymbol, String tradingDay);

	List<BarDO> findByUnifiedSymbolAndTradingDayBetween(String unifiedSymbol, String startTradingDay, String endTradingDay);

	boolean existsByUnifiedSymbolAndActionTimestampAndBarInterval(String unifiedSymbol, Long actionTimestamp, String barInterval);
	
	void deleteByExpiredAtBefore(long expiredAt);
}
