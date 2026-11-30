package dev.gnad.SpringModulith.module.ScheduleSharing.domain.dto;

import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.DetailLevel;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.Relation;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.ShareScope;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Request and response shapes of schedule sharing. */
public final class ScheduleDtos {

    private ScheduleDtos() {
    }

    public record CreateShareDto(
            @NotNull Integer viewerId,
            Relation relation,
            @NotNull ShareScope scope,
            @NotNull DetailLevel detailLevel,
            Set<Integer> listIds
    ) {
    }

    /** Every field optional; listIds replaces the selection when given. */
    public record UpdateShareDto(
            Relation relation,
            ShareScope scope,
            DetailLevel detailLevel,
            Set<Integer> listIds
    ) {
    }

    public record ListRefDto(Integer id, String topic) {
    }

    public record ShareDto(
            Integer id,
            UserSummaryDto owner,
            UserSummaryDto viewer,
            Relation relation,
            ShareScope scope,
            DetailLevel detailLevel,
            List<ListRefDto> lists,
            LocalDateTime createdAt
    ) {
    }

    /**
     * One task on the day. Under BUSY_ONLY: taskId and done are null and name is "Busy".
     * {@code anytime} = the task has no end time.
     */
    public record ScheduleItemDto(
            Integer taskId,
            String name,
            LocalDateTime start,
            LocalDateTime end,
            Boolean done,
            boolean anytime
    ) {
    }

    /** Under BUSY_ONLY all items are in one group with listId null and topic "Busy". */
    public record ScheduleListDto(
            Integer listId,
            String topic,
            boolean isProject,
            List<ScheduleItemDto> items
    ) {
    }

    public record DayScheduleDto(
            UserSummaryDto owner,
            LocalDate date,
            DetailLevel detailLevel,
            int totalTasks,
            Integer doneTasks,
            List<ScheduleListDto> lists,
            /** First later day with a visible task, or null. Lets the client point an empty day to it. */
            LocalDate nextDate
    ) {
    }

    public record DayCountDto(LocalDate date, int totalTasks, Integer doneTasks) {
    }

    public record WeekScheduleDto(
            UserSummaryDto owner,
            LocalDate start,
            DetailLevel detailLevel,
            List<DayCountDto> days
    ) {
    }

    /** Pushed on /topic/schedules/{ownerId}: "something changed, fetch the day again". */
    public record ScheduleChangedDto(Integer ownerId, LocalDateTime at) {
    }
}
