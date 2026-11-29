package dev.gnad.SpringModulith.module.Collaboration.service;

import dev.gnad.SpringModulith.common.websocket.publisher.RealtimePublisher;
import dev.gnad.SpringModulith.module.Auth.domain.dto.UserSummaryDto;
import dev.gnad.SpringModulith.module.Auth.service.AuthService;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ActivityType;
import dev.gnad.SpringModulith.module.Collaboration.domain.Enum.ListPermission;
import dev.gnad.SpringModulith.module.Collaboration.domain.dto.CollaborationDtos.ActivityDto;
import dev.gnad.SpringModulith.module.Collaboration.domain.dto.CollaborationDtos.ListEventDto;
import dev.gnad.SpringModulith.module.Collaboration.domain.entity.ListActivity;
import dev.gnad.SpringModulith.module.Collaboration.domain.event.ListChangedEvent;
import dev.gnad.SpringModulith.module.Collaboration.internal.repository.ListActivityRepository;
import dev.gnad.SpringModulith.module.ToDoList.domain.entity.ToDoList;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Records list activity, pushes it to /topic/lists/{id} and announces the change
 * to other modules (schedule viewers) through {@link ListChangedEvent}.
 */
@Service
public class ActivityService {

    public static final String LIST_TOPIC_PREFIX = "/topic/lists/";
    private static final int DETAIL_LENGTH = 500;
    private static final int MAX_PAGE_SIZE = 100;

    private final ListActivityRepository activityRepository;
    private final ListAccessService accessService;
    private final AuthService authService;
    private final RealtimePublisher realtimePublisher;
    private final ApplicationEventPublisher eventPublisher;

    public ActivityService(ListActivityRepository activityRepository,
                           ListAccessService accessService,
                           AuthService authService,
                           RealtimePublisher realtimePublisher,
                           ApplicationEventPublisher eventPublisher) {
        this.activityRepository = activityRepository;
        this.accessService = accessService;
        this.authService = authService;
        this.realtimePublisher = realtimePublisher;
        this.eventPublisher = eventPublisher;
    }

    public void record(ToDoList list, Integer actorId, ActivityType type, Integer taskId, String detail) {
        String trimmed = truncate(detail);
        if (type.isStored()) {
            activityRepository.save(new ListActivity(list, actorId, type, taskId, trimmed));
        }
        realtimePublisher.toTopic(
                LIST_TOPIC_PREFIX + list.getId(),
                new ListEventDto(type, list.getId(), actorId, taskId, trimmed, LocalDateTime.now()));

        Integer ownerId = list.getUser() == null ? null : list.getUser().getId();
        eventPublisher.publishEvent(new ListChangedEvent(list.getId(), ownerId, list.isPrivate()));
    }

    /** Activity feed, newest first, older than {@code beforeId} when given. */
    public List<ActivityDto> feed(Integer listId, Integer userId, Integer beforeId, int size) {
        accessService.require(listId, userId, ListPermission.VIEW);
        Pageable limit = PageRequest.of(0, Math.max(1, Math.min(size, MAX_PAGE_SIZE)));
        List<ListActivity> entries = beforeId == null
                ? activityRepository.findByToDoList_IdOrderByIdDesc(listId, limit)
                : activityRepository.findByToDoList_IdAndIdLessThanOrderByIdDesc(listId, beforeId, limit);

        Set<Integer> actorIds = new HashSet<>();
        entries.forEach(e -> actorIds.add(e.getActorId()));
        Map<Integer, UserSummaryDto> actors = authService.findSummaries(actorIds);

        return entries.stream()
                .map(e -> new ActivityDto(
                        e.getId(),
                        e.getType(),
                        actors.getOrDefault(e.getActorId(), UserSummaryDto.unknown(e.getActorId())),
                        e.getTaskId(),
                        e.getDetail(),
                        e.getCreatedAt()))
                .toList();
    }

    private static String truncate(String detail) {
        if (detail == null || detail.length() <= DETAIL_LENGTH) {
            return detail;
        }
        return detail.substring(0, DETAIL_LENGTH - 3) + "...";
    }
}
