package org.dromara.northstar.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.junit.jupiter.api.Test;

class ChartDataServiceTest {

	@Test
	void shouldParseBlankSpecsAsEmpty() {
		assertThat(ChartDataService.parseSpecs(null)).isEmpty();
		assertThat(ChartDataService.parseSpecs("")).isEmpty();
		assertThat(ChartDataService.parseSpecs("  ")).isEmpty();
	}

	@Test
	void shouldParseSpecsJson() {
		List<IndicatorSpec> specs = ChartDataService.parseSpecs(
				"[{\"type\":\"MA\",\"params\":{\"p1\":20}},{\"type\":\"VOL\"}]");
		assertThat(specs).hasSize(2);
		assertThat(specs.getFirst().type()).isEqualTo("MA");
		assertThat(specs.getFirst().params()).containsEntry("p1", 20);
		assertThat(specs.get(1).type()).isEqualTo("VOL");
	}

	@Test
	void shouldRejectIllegalSpecsJson() {
		assertThatThrownBy(() -> ChartDataService.parseSpecs("not-a-json"))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
