package org.dromara.northstar.data;

import java.util.List;
import java.util.Optional;

import org.dromara.northstar.common.model.review.ReviewNote;

/**
 * 复盘批注持久化
 */
public interface IReviewNoteRepository {

	/**
	 * 保存（新增或更新）批注
	 * @param note
	 */
	void save(ReviewNote note);

	/**
	 * 按ID查询
	 * @param id
	 * @return
	 */
	Optional<ReviewNote> findById(String id);

	/**
	 * 按账号查询全部批注
	 * @param accountId
	 * @return
	 */
	List<ReviewNote> findByAccount(String accountId);

	/**
	 * 查询全部批注（孤儿清理用）
	 * @return
	 */
	List<ReviewNote> findAll();

	/**
	 * 批量删除（孤儿批注清理）
	 * @param ids
	 */
	void deleteByIds(List<String> ids);
}
