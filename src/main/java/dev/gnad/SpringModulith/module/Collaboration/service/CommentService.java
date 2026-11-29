package dev.gnad.SpringModulith.module.Collaboration.service;

import dev.gnad.SpringModulith.common.api.exception.BadRequestException;
import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.common.notification.domain.MessageType;
import dev.gnad.SpringModulith.common.notification.service.NotificationService;
import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ActivityType;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListPermission;
import dev.gnad.SpringModulith.module.Collaboration.domain.dto.CollaborationDtos.CommentDto;
import dev.gnad.SpringModulith.module.Collaboration.domain.entity.TaskComment;
import dev.gnad.SpringModulith.module.Collaboration.internal.repository.TaskCommentRepository;
import dev.gnad.SpringModulith.module.Task.domain.entity.Task;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Comments on tasks, visible to everyone with access to the list (viewers may comment too). */
@Service
public class CommentService {

    private final TaskCommentRepository commentRepository;
    private final ListAccessService accessService;
    private final ActivityService activityService;
    private final AuthService authService;
    private final NotificationService notificationService;

    public CommentService(TaskCommentRepository commentRepository,
                          ListAccessService accessService,
                          ActivityService activityService,
                          AuthService authService,
                          NotificationService notificationService) {
        this.commentRepository = commentRepository;
        this.accessService = accessService;
        this.activityService = activityService;
        this.authService = authService;
        this.notificationService = notificationService;
    }

    public Page<CommentDto> list(Integer taskId, Integer userId, Pageable pageable) {
        accessService.requireTask(taskId, userId, ListPermission.VIEW);
        Page<TaskComment> page = commentRepository.findByTask_IdOrderByCreatedAtAscIdAsc(taskId, pageable);

        Set<Integer> authorIds = new HashSet<>();
        page.forEach(c -> authorIds.add(c.getAuthorId()));
        Map<Integer, UserSummaryDto> authors = authService.findSummaries(authorIds);
        return page.map(c -> toDto(c, authors));
    }

    @Transactional
    public CommentDto add(Integer taskId, Integer userId, String content) {
        Task task = accessService.requireTask(taskId, userId, ListPermission.COMMENT);
        TaskComment comment = commentRepository.save(new TaskComment(task, userId, normalize(content)));
        ToDoList list = task.getToDoList();

        activityService.record(list, userId, ActivityType.COMMENT_ADDED, task.getId(), task.getName());
        notifyTaskPeople(task, list, userId);

        return toDto(comment, authService.findSummaries(List.of(userId)));
    }

    @Transactional
    public CommentDto edit(Integer commentId, Integer userId, String content) {
        TaskComment comment = commentRepository.findById(commentId)
                .filter(c -> c.getAuthorId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Comment not found"));
        // The author may have lost access to the list since writing it.
        Task task = accessService.requireTask(comment.getTask().getId(), userId, ListPermission.COMMENT);

        comment.edit(normalize(content));
        commentRepository.save(comment);
        activityService.record(task.getToDoList(), userId, ActivityType.COMMENT_UPDATED, task.getId(), task.getName());
        return toDto(comment, authService.findSummaries(List.of(userId)));
    }

    /** The author, or the owner of the list, may delete a comment. */
    @Transactional
    public void delete(Integer commentId, Integer userId) {
        TaskComment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new NotFoundException("Comment not found"));
        Task task = accessService.requireTask(comment.getTask().getId(), userId, ListPermission.VIEW);
        ToDoList list = task.getToDoList();
        if (!comment.getAuthorId().equals(userId) && !accessService.isOwner(list, userId)) {
            throw new NotFoundException("Comment not found");
        }
        commentRepository.delete(comment);
        activityService.record(list, userId, ActivityType.COMMENT_DELETED, task.getId(), task.getName());
    }

    /** Notifies the task's creator (the owner for older tasks) and its assignee. */
    private void notifyTaskPeople(Task task, ToDoList list, Integer authorId) {
        Set<Integer> recipients = new LinkedHashSet<>();
        Integer creator = task.getCreatedById() != null ? task.getCreatedById() : list.getUser().getId();
        recipients.add(creator);
        if (task.getAssigneeId() != null) {
            recipients.add(task.getAssigneeId());
        }
        recipients.remove(authorId);
        recipients.removeIf(id -> accessService.roleOf(list, id) == null);
        if (recipients.isEmpty()) {
            return;
        }

        String authorName = authService.findSummaries(List.of(authorId))
                .getOrDefault(authorId, UserSummaryDto.unknown(authorId))
                .username();
        Map<String, String> data = Map.of(
                "screen", "task",
                "taskId", String.valueOf(task.getId()),
                "listId", String.valueOf(list.getId()));
        for (Integer recipient : recipients) {
            notificationService.notify(recipient, MessageType.TASK_COMMENTED, task.getName(), authorName, data);
        }
    }

    private static String normalize(String content) {
        if (content == null || content.isBlank()) {
            throw new BadRequestException("Comment cannot be empty");
        }
        String trimmed = content.strip();
        if (trimmed.length() > TaskComment.MAX_LENGTH) {
            throw new BadRequestException("Comment must be at most " + TaskComment.MAX_LENGTH + " characters");
        }
        return trimmed;
    }

    private static CommentDto toDto(TaskComment comment, Map<Integer, UserSummaryDto> authors) {
        Integer authorId = comment.getAuthorId();
        return new CommentDto(
                comment.getId(),
                comment.getTask().getId(),
                authors.getOrDefault(authorId, UserSummaryDto.unknown(authorId)),
                comment.getContent(),
                comment.getCreatedAt(),
                comment.getEditedAt());
    }
}
