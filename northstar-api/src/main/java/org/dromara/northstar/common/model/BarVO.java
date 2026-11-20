package org.dromara.northstar.common.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class BarVO {

	private long timestamp;
	
	private double open;
	
	private double close;
	
	private double high;
	
	private double low;
	
	private double volume;
	
	private double turnover;
	
	private long oi;
	
	private String tradingDay;
	
	private String interval; // 周期分钟
	
}
