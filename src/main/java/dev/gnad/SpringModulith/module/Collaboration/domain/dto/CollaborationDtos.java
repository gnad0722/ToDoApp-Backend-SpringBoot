package dev.gnad.SpringModulith.module.Collaboration.domain.dto;

import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ActivityType;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListRole;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.MemberStatus;
import dev.gnad.SpringModulith.module.Collaboration.domain.entity.TaskComment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

/** Request and response shapes of the collaboration API. */
public final class CollaborationDtos {

    private CollaborationDtos() {
    }

    // ---------- Members ----------

    public record InviteMembersDto(
            @NotEmpty @Size(max = 20) List<@NotNull Integer> userIds,
            @NotNull ListRole role
    ) {
    }

    public record ChangeRoleDto(@NotNull ListRole role) {
    }

    /** The owner appears as a member with role OWNER and status ACTIVE. */
    public record MemberDto(
            UserSummaryDto user,
            ListRole role,
            MemberStatus status,
            LocalDateTime joinedAt,
            long assignedTasks,
            long completedTasks
    ) {
    }

    public record InvitationDto(
            Integer id,
            Integer listId,
            String topic,
            boolean isProject,
            UserSummaryDto owner,
            ListRole role,
            LocalDateTime invitedAt
    ) {
    }

    public record SharedListDto(
            Integer listId,
            String topic,
            boolean isProject,
            UserSummaryDto owner,
            ListRole myRole,
            LocalDateTime startTime,
            Integer numTask,
            Integer numCompleteTask,
            LocalDateTime joinedAt
    ) {
    }

    // ---------- Tasks ----------

    /** {@code userId} null = unassign. */
    public record AssignTaskDto(Integer userId) {
    }

    // ---------- Comments ----------

    public record CommentRequestDto(
            @NotBlank @Size(max = TaskComment.MAX_LENGTH) String content
    ) {
    }

    public record CommentDto(
            Integer id,
            Integer taskId,
            UserSummaryDto author,
            String content,
            LocalDateTime createdAt,
            LocalDateTime editedAt
    ) {
    }

    // ---------- Activity / live events ----------

    public record ActivityDto(
            Integer id,
            ActivityType type,
            UserSummaryDto actor,
            Integer taskId,
            String detail,
            LocalDateTime createdAt
    ) {
    }

    /** Pushed on /topic/lists/{listId}; clients refresh the affected task or list. */
    public record ListEventDto(
            ActivityType type,
            Integer listId,
            Integer actorId,
            Integer taskId,
            String detail,
            LocalDateTime at
    ) {
    }
}
