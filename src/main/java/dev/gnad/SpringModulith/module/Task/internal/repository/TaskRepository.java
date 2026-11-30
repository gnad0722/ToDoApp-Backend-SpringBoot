package dev.gnad.SpringModulith.module.Task.internal.repository;

import dev.gnad.SpringModulith.common.database.BaseRepository;
import dev.gnad.SpringModulith.module.Task.domain.entity.Task;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Repository
public interface TaskRepository  extends BaseRepository<Task> {

    Page<Task> findByAssigneeId(Integer assigneeId, Pageable pageable);

    /** Per assignee of a list: [assigneeId, assigned count, completed count]. */
    @Query("""
            select t.assigneeId, count(t), sum(case when t.isDone = true then 1 else 0 end)
            from Task t
            where t.toDoList.id = :listId and t.assigneeId is not null
            group by t.assigneeId
            """)
    List<Object[]> countByAssignee(@Param("listId") Integer listId);

    /** Unassigns a user's open tasks in a list (member removed, left, or became a viewer). */
    @Modifying
    @Query("""
            update Task t set t.assigneeId = null, t.assignedById = null
            where t.toDoList.id = :listId and t.assigneeId = :userId and t.isDone = false
            """)
    int unassignOpenTasks(@Param("listId") Integer listId, @Param("userId") Integer userId);

    /**
     * Tasks of an owner's lists whose time overlaps [start, end). A task without an
     * end time occupies only its start instant.
     */
    @Query("""
            select t from Task t join fetch t.toDoList l
            where l.user.id = :ownerId
              and (:includePrivate = true or l.isPrivate = false)
              and t.expectStart is not null
              and t.expectStart < :end
              and ((t.expectEnd is null and t.expectStart >= :start)
                   or (t.expectEnd is not null and t.expectEnd >= :start))
            order by t.expectStart asc, t.id asc
            """)
    List<Task> findOwnerTasksBetween(@Param("ownerId") Integer ownerId,
                                     @Param("start") LocalDateTime start,
                                     @Param("end") LocalDateTime end,
                                     @Param("includePrivate") boolean includePrivate);

    /**
     * Earliest start, at or after {@code after}, of a task in the owner's lists.
     * With {@code allLists = false} only the lists in {@code listIds} count
     * (pass a non-empty placeholder when allLists is true).
     */
    @Query("""
            select min(t.expectStart) from Task t join t.toDoList l
            where l.user.id = :ownerId
              and (:includePrivate = true or l.isPrivate = false)
              and (:allLists = true or l.id in :listIds)
              and t.expectStart >= :after
            """)
    LocalDateTime findNextOwnerTaskStart(@Param("ownerId") Integer ownerId,
                                         @Param("after") LocalDateTime after,
                                         @Param("includePrivate") boolean includePrivate,
                                         @Param("allLists") boolean allLists,
                                         @Param("listIds") Collection<Integer> listIds);
}
