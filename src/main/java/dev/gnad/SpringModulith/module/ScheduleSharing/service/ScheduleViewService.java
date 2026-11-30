package dev.gnad.SpringModulith.module.ScheduleSharing.service;

import dev.gnad.SpringModulith.common.api.exception.NotFoundException;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Project.domain.entity.Project;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.DetailLevel;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.Enum.ShareScope;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.dto.ScheduleDtos.*;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.entity.ScheduleShare;
import dev.gnad.SpringModulith.module.Task.domain.entity.Task;
import dev.gnad.SpringModulith.module.Task.service.TaskService;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Builds the read-only day and week views of an owner's schedule for a viewer
 * (or for the owner themselves, who always sees everything including private lists).
 */
@Service
public class ScheduleViewService {

    private static final String BUSY = "Busy";

    private final ScheduleShareService shareService;
    private final TaskService taskService;
    private final AuthService authService;

    public ScheduleViewService(ScheduleShareService shareService,
                               TaskService taskService,
                               AuthService authService) {
        this.shareService = shareService;
        this.taskService = taskService;
        this.authService = authService;
    }

    @Transactional(readOnly = true)
    public DayScheduleDto day(Integer ownerId, Integer viewerId, LocalDate date) {
        ViewAccess access = requireAccess(ownerId, viewerId);
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        List<Task> tasks = visibleTasks(ownerId, access, start, end);

        int total = tasks.size();
        Integer done = access.detailLevel() == DetailLevel.FULL
                ? (int) tasks.stream().filter(Task::isDone).count()
                : null;

        return new DayScheduleDto(
                authService.findSummary(ownerId),
                date,
                access.detailLevel(),
                total,
                done,
                group(tasks, access.detailLevel()),
                nextDate(ownerId, access, end));
    }

    @Transactional(readOnly = true)
    public WeekScheduleDto week(Integer ownerId, Integer viewerId, LocalDate startDate) {
        ViewAccess access = requireAccess(ownerId, viewerId);
        LocalDateTime start = startDate.atStartOfDay();
        List<Task> tasks = visibleTasks(ownerId, access, start, start.plusDays(7));

        List<DayCountDto> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate day = startDate.plusDays(i);
            LocalDateTime dayStart = day.atStartOfDay();
            LocalDateTime dayEnd = dayStart.plusDays(1);
            List<Task> onDay = tasks.stream().filter(t -> overlaps(t, dayStart, dayEnd)).toList();
            Integer done = access.detailLevel() == DetailLevel.FULL
                    ? (int) onDay.stream().filter(Task::isDone).count()
                    : null;
            days.add(new DayCountDto(day, onDay.size(), done));
        }
        return new WeekScheduleDto(authService.findSummary(ownerId), startDate, access.detailLevel(), days);
    }

    /** True when the viewer may see (and subscribe to live updates of) the owner's schedule. */
    public boolean canView(Integer ownerId, Integer viewerId) {
        return ownerId.equals(viewerId) || shareService.findValidShare(ownerId, viewerId).isPresent();
    }

    // ---------- Helpers ----------

    private ViewAccess requireAccess(Integer ownerId, Integer viewerId) {
        if (ownerId.equals(viewerId)) {
            return new ViewAccess(true, null, DetailLevel.FULL);
        }
        ScheduleShare share = shareService.findValidShare(ownerId, viewerId)
                .orElseThrow(() -> new NotFoundException("Schedule not found"));
        return new ViewAccess(false, share, share.getDetailLevel());
    }

    private List<Task> visibleTasks(Integer ownerId, ViewAccess access, LocalDateTime start, LocalDateTime end) {
        return taskService.findOwnerTasksBetween(ownerId, start, end, access.self()).stream()
                .filter(t -> access.self() || access.share().includesList(t.getToDoList().getId()))
                .toList();
    }

    /** Day of the next visible task starting at or after {@code after}; same list rules as the day view. */
    private LocalDate nextDate(Integer ownerId, ViewAccess access, LocalDateTime after) {
        Set<Integer> listIds = access.self() || access.share().getScope() == ShareScope.ALL
                ? null
                : access.share().getListIds();
        return taskService.findNextOwnerTaskStart(ownerId, after, access.self(), listIds)
                .map(LocalDateTime::toLocalDate)
                .orElse(null);
    }

    private List<ScheduleListDto> group(List<Task> tasks, DetailLevel level) {
        if (level == DetailLevel.BUSY_ONLY) {
            if (tasks.isEmpty()) {
                return List.of();
            }
            List<ScheduleItemDto> items = tasks.stream()
                    .map(t -> new ScheduleItemDto(null, BUSY, t.getExpectStart(), t.getExpectEnd(), null,
                            t.getExpectEnd() == null))
                    .toList();
            return List.of(new ScheduleListDto(null, BUSY, false, items));
        }

        Map<Integer, ToDoList> lists = new LinkedHashMap<>();
        Map<Integer, List<ScheduleItemDto>> itemsByList = new LinkedHashMap<>();
        for (Task task : tasks) {
            ToDoList list = task.getToDoList();
            lists.putIfAbsent(list.getId(), list);
            itemsByList.computeIfAbsent(list.getId(), id -> new ArrayList<>())
                    .add(new ScheduleItemDto(
                            task.getId(),
                            task.getName(),
                            task.getExpectStart(),
                            task.getExpectEnd(),
                            task.isDone(),
                            task.getExpectEnd() == null));
        }
        return lists.values().stream()
                .map(list -> new ScheduleListDto(
                        list.getId(),
                        list.getTopic(),
                        list instanceof Project,
                        itemsByList.get(list.getId())))
                .toList();
    }

    /** Same rule as TaskRepository.findOwnerTasksBetween, for one day of a week. */
    private static boolean overlaps(Task task, LocalDateTime start, LocalDateTime end) {
        LocalDateTime taskStart = task.getExpectStart();
        LocalDateTime taskEnd = task.getExpectEnd();
        if (taskStart == null || !taskStart.isBefore(end)) {
            return false;
        }
        return taskEnd == null ? !taskStart.isBefore(start) : !taskEnd.isBefore(start);
    }

    private record ViewAccess(boolean self, ScheduleShare share, DetailLevel detailLevel) {
    }
}
