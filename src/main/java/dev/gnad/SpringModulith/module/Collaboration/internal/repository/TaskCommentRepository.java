package dev.gnad.SpringModulith.module.Collaboration.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.Collaboration.domain.entity.TaskComment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
public interface TaskCommentRepository extends BaseRepository<TaskComment> {

    Page<TaskComment> findByTask_IdOrderByCreatedAtAscIdAsc(Integer taskId, Pageable pageable);
}
