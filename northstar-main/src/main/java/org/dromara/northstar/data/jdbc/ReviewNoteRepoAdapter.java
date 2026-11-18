package org.dromara.northstar.data.jdbc;

import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

import org.dromara.northstar.common.model.review.ReviewNote;
import org.dromara.northstar.data.IReviewNoteRepository;
import org.dromara.northstar.data.jdbc.entity.ReviewNoteDO;

public class ReviewNoteRepoAdapter implements IReviewNoteRepository {

	private ReviewNoteRepository delegate;

	public ReviewNoteRepoAdapter(ReviewNoteRepository delegate) {
		this.delegate = delegate;
	}

	@Override
	public void save(ReviewNote note) {
		delegate.save(ReviewNoteDO.convertFrom(note));
	}

	@Override
	public Optional<ReviewNote> findById(String id) {
		return delegate.findById(id).map(ReviewNoteDO::convertTo);
	}

	@Override
	public List<ReviewNote> findByAccount(String accountId) {
		return delegate.findByAccountId(accountId).stream()
				.map(ReviewNoteDO::convertTo)
				.toList();
	}

	@Override
	public List<ReviewNote> findAll() {
		return StreamSupport.stream(delegate.findAll().spliterator(), false)
				.map(ReviewNoteDO::convertTo)
				.toList();
	}

	@Override
	public void deleteByIds(List<String> ids) {
		delegate.deleteAllById(ids);
	}
}
