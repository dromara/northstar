package org.dromara.northstar.review.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.function.Supplier;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.review.ReviewNote;
import org.dromara.northstar.common.model.review.SummaryStatus;
import org.dromara.northstar.common.model.review.Verdict;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.alibaba.fastjson2.JSONObject;

import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;

class ReviewLlmServiceTest {

	private static ReviewNote noteOf(long openTimestamp, String summary) {
		return new ReviewNote("id-" + openTimestamp, "acc", "T1", "T2", "rb2505@SHFE@FUTURES@CTP",
				PositionDirectionEnum.PD_Long, 1, 3500, 3600, openTimestamp, openTimestamp + 60_000, 100, 10,
				List.of(), Verdict.POSITIVE, "理由", null, List.of(), summary, SummaryStatus.CONFIRMED, 1, 1);
	}

	@Test
	void buildDistillPrompt_shouldCapNotesWithinCharBudget() {
		ReviewLlmService service = new ReviewLlmService();
		// 升序三条记录：最近一条 5 万字符，中间一条 5 万字符（超出剩余预算），最早一条很短
		List<ReviewNote> notes = List.of(
				noteOf(1_000_000, "短总结"),
				noteOf(2_000_000, "长".repeat(50_000)),
				noteOf(3_000_000, "长".repeat(50_000)));
		String prompt = ReflectionTestUtils.invokeMethod(service, "buildDistillPrompt", notes);
		assertThat(prompt).contains("已判定复盘记录共3条").contains("仅纳入最近1条");
	}

	@Test
	void parseAssertJson_shouldAcceptPlainJson() {
		JSONObject obj = ReviewLlmService.parseAssertJson(
				"{\"verdict\":\"FAVORABLE\",\"confidence\":70,\"reasoning\":\"理由\"}");
		assertThat(obj).isNotNull();
		assertThat(obj.getString("verdict")).isEqualTo("FAVORABLE");
	}

	@Test
	void parseAssertJson_shouldAcceptFencedJsonAndEmbeddedText() {
		JSONObject fenced = ReviewLlmService.parseAssertJson(
				"分析如下：\n```json\n{\"verdict\":\"NEUTRAL\",\"confidence\":50,\"reasoning\":\"观望\"}\n```");
		assertThat(fenced).isNotNull();
		assertThat(fenced.getString("verdict")).isEqualTo("NEUTRAL");

		JSONObject embedded = ReviewLlmService.parseAssertJson(
				"结论：{\"verdict\":\"UNFAVORABLE\",\"confidence\":30,\"reasoning\":\"不适合\"} 以上");
		assertThat(embedded).isNotNull();
	}

	@Test
	void parseAssertJson_shouldRejectInvalidContent() {
		assertThat(ReviewLlmService.parseAssertJson(null)).isNull();
		assertThat(ReviewLlmService.parseAssertJson("")).isNull();
		assertThat(ReviewLlmService.parseAssertJson("不是JSON")).isNull();
		assertThat(ReviewLlmService.parseAssertJson("{\"confidence\":50}")).isNull();
		assertThat(ReviewLlmService.parseAssertJson("{\"verdict\":\"UNKNOWN\"}")).isNull();
	}

	@Test
	void awaitShouldReturnResultAndPreserveBusinessException() {
		ReviewLlmService service = new ReviewLlmService();
		try {
			Object result = ReflectionTestUtils.invokeMethod(service, "await", (Supplier<Object>) () -> "ok");
			assertThat(result).isEqualTo("ok");
			IllegalArgumentException error = new IllegalArgumentException("invalid");
			assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(service, "await", (Supplier<Object>) () -> {
				throw error;
			})).isSameAs(error);
		} finally {
			service.shutdown();
		}
	}

	@Test
	void suggestInterval_shouldFollowHoldingDurationMapping() {
		assertThat(ReviewLlmService.suggestInterval(30 * 60_000L)).isEqualTo(Interval.M1);
		assertThat(ReviewLlmService.suggestInterval(2 * 3_600_000L)).isEqualTo(Interval.M5);
		assertThat(ReviewLlmService.suggestInterval(12 * 3_600_000L)).isEqualTo(Interval.M15);
		assertThat(ReviewLlmService.suggestInterval(2L * 24 * 3_600_000L)).isEqualTo(Interval.M30);
		assertThat(ReviewLlmService.suggestInterval(5L * 24 * 3_600_000L)).isEqualTo(Interval.H1);
		assertThat(ReviewLlmService.suggestInterval(10L * 24 * 3_600_000L)).isEqualTo(Interval.D1);
	}
}
