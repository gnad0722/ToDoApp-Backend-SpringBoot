package dev.gnad.SpringModulith.module.Collaboration.domain.entity;

import dev.gnad.SpringModulith.common.domain.BaseEntity;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ActivityType;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * One entry of a list's activity feed ("Lan completed 'Buy tickets'").
 * {@code taskId} is a plain id, so the entry survives the task being deleted.
 */
@Entity
@Table(
        name = "list_activity",
        indexes = @Index(name = "idx_list_activity_list", columnList = "to_do_list_id, id")
)
public class ListActivity extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "to_do_list_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ToDoList toDoList;

    @Column(nullable = false)
    private Integer actorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ActivityType type;

    private Integer taskId;

    /** Short human-readable detail: the task name, a member's name, a comment preview. */
    @Column(length = 500)
    private String detail;

    public ListActivity() {
    }

    public ListActivity(ToDoList toDoList, Integer actorId, ActivityType type, Integer taskId, String detail) {
        this.toDoList = toDoList;
        this.actorId = actorId;
        this.type = type;
        this.taskId = taskId;
        this.detail = detail;
    }

    public ToDoList getToDoList() {
        return toDoList;
    }

    public Integer getActorId() {
        return actorId;
    }

    public ActivityType getType() {
        return type;
    }

    public Integer getTaskId() {
        return taskId;
    }

    public String getDetail() {
        return detail;
    }
}
