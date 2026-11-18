package org.dromara.northstar.data.jdbc;

import java.util.List;

import org.dromara.northstar.data.jdbc.entity.ReviewNoteDO;
import org.springframework.data.repository.CrudRepository;

public interface ReviewNoteRepository extends CrudRepository<ReviewNoteDO, String>{

	List<ReviewNoteDO> findByAccountId(String accountId);
}
