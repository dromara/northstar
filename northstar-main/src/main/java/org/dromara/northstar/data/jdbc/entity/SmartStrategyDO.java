package org.dromara.northstar.data.jdbc.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import org.dromara.northstar.common.model.review.SmartStrategy;

import com.alibaba.fastjson2.JSON;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Entity
@Table(name="SMART_STRATEGY", indexes = {
		@Index(name="idx_smartStrategy_account", columnList = "accountId"),
		@Index(name="idx_smartStrategy_enabled", columnList = "enabled")
})
public class SmartStrategyDO {

	@Id
	private String id;
	private String accountId;
	private boolean enabled;
	@Lob
	private String dataStr;

	public static SmartStrategyDO convertFrom(SmartStrategy strategy) {
		return new SmartStrategyDO(strategy.id(), strategy.accountId(), strategy.enabled(), JSON.toJSONString(strategy));
	}

	public SmartStrategy convertTo() {
		return JSON.parseObject(dataStr, SmartStrategy.class);
	}
}
