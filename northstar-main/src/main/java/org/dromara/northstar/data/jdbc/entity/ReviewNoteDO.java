package org.dromara.northstar.data.jdbc.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import org.dromara.northstar.common.model.review.ReviewNote;
import org.dromara.northstar.common.model.review.SummaryStatus;

import com.alibaba.fastjson2.JSON;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Entity
@Table(name="REVIEW_NOTE", uniqueConstraints = {
		@UniqueConstraint(name = "uk_review_note_deal", columnNames = {"accountId", "openTradeId", "closeTradeId"})
}, indexes = {
		@Index(name="idx_reviewNote_account", columnList = "accountId"),
		@Index(name="idx_reviewNote_contract", columnList = "contractId"),
		@Index(name="idx_reviewNote_summaryStatus", columnList = "summaryStatus"),
		@Index(name="idx_reviewNote_openTimestamp", columnList = "openTimestamp")
})
public class ReviewNoteDO {

	@Id
	private String id;
	private String accountId;
	private String openTradeId;
	private String closeTradeId;
	private String contractId;
	private String summaryStatus;
	private long openTimestamp;
	@Lob
	private String dataStr;

	public static ReviewNoteDO convertFrom(ReviewNote note) {
		return new ReviewNoteDO(note.id(), note.accountId(), note.openTradeId(), note.closeTradeId(),
				note.contractId(),
				note.summaryStatus() == null ? SummaryStatus.NONE.name() : note.summaryStatus().name(),
				note.openTimestamp(), JSON.toJSONString(note));
	}

	public ReviewNote convertTo() {
		return JSON.parseObject(dataStr, ReviewNote.class);
	}
}
