package org.dromara.northstar.app.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.indicator.meta.IndicatorTypeInfo;
import org.junit.jupiter.api.Test;

class IndicatorTypeServiceTest {

	private final IndicatorTypeService service = new IndicatorTypeService();

	@Test
	void shouldGenerateSelfDescribingMetadataFromAnnotations() {
		List<IndicatorTypeInfo> all = service.all();
		Map<String, IndicatorTypeInfo> byType = all.stream()
				.collect(Collectors.toMap(IndicatorTypeInfo::type, Function.identity()));

		// 目录内全部类型齐备（新增指标只需在实现类上标注 @ChartIndicatorType）
		assertThat(byType.keySet()).containsExactlyInAnyOrder(
				"MA", "EMA", "SMA", "BOLL", "SAR", "BBI", "PBX", "SP", "ZIGZAG",
				"VOL", "OI", "MACD", "WR", "KDJ", "RSI", "PSY", "OBV", "ROC", "BIAS", "CCI", "MTM", "DMI", "DMA");

		// 主副图归属由指标实现自描述（探针实例的 placement()）
		assertThat(byType.get("MA").placement()).isEqualTo(IndicatorPlacement.MAIN);
		assertThat(byType.get("BOLL").placement()).isEqualTo(IndicatorPlacement.MAIN);
		assertThat(byType.get("MACD").placement()).isEqualTo(IndicatorPlacement.SUB);
		assertThat(byType.get("VOL").placement()).isEqualTo(IndicatorPlacement.SUB);

		// 多值标记来自实现的接口，参数个数来自注解
		assertThat(byType.get("MACD").multiValued()).isTrue();
		assertThat(byType.get("MACD").paramCount()).isEqualTo(3);
		assertThat(byType.get("BOLL").multiValued()).isTrue();
		assertThat(byType.get("MA").multiValued()).isFalse();
		assertThat(byType.get("MA").paramCount()).isEqualTo(1);
		assertThat(byType.get("MA").defaultParams()).containsExactly(20);
		assertThat(byType.get("VOL").paramCount()).isZero();

		// 多周期规则：单参数的单值指标
		assertThat(byType.get("MA").multiPeriod()).isTrue();
		assertThat(byType.get("CCI").multiPeriod()).isTrue();
		assertThat(byType.get("SMA").multiPeriod()).isFalse();
		assertThat(byType.get("MACD").multiPeriod()).isFalse();
		assertThat(byType.get("VOL").multiPeriod()).isFalse();

		// 查询大小写不敏感
		assertThat(service.of("macd")).isPresent();
		assertThat(service.of("unknown")).isEmpty();
	}
}
