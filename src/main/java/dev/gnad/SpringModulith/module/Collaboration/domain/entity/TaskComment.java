package dev.gnad.SpringModulith.module.Collaboration.domain.entity;

import dev.gnad.SpringModulith.common.domain.BaseEntity;
import dev.gnad.SpringModulith.module.Task.domain.entity.Task;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

/**
 * A comment on a task, visible to everyone with access to the list. Unlike the
 * one-to-one Note (the owner's private note), a task can have many comments.
 */
@Entity
@Table(
        name = "task_comment",
        indexes = @Index(name = "idx_task_comment_task", columnList = "task_id, createdAt")
)
public class TaskComment extends BaseEntity {

    public static final int MAX_LENGTH = 2000;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Task task;

    @Column(nullable = false)
    private Integer authorId;

    @Column(nullable = false, length = MAX_LENGTH)
    private String content;

    private LocalDateTime editedAt;

    public TaskComment() {
    }

    public TaskComment(Task task, Integer authorId, String content) {
        this.task = task;
        this.authorId = authorId;
        this.content = content;
    }

    public void edit(String newContent) {
        this.content = newContent;
        this.editedAt = LocalDateTime.now();
        this.setLastModifiedAt(this.editedAt);
    }

    public Task getTask() {
        return task;
    }

    public Integer getAuthorId() {
        return authorId;
    }

    public String getContent() {
        return content;
    }

    public LocalDateTime getEditedAt() {
        return editedAt;
    }
}
