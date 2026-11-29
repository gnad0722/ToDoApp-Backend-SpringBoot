package dev.gnad.SpringModulith.module.ScheduleSharing.service;

import dev.gnad.SpringModulith.common.websocket.publisher.RealtimePublisher;
import dev.gnad.SpringModulith.common.websocket.security.TopicSubscriptionAuthorizer;
import dev.gnad.SpringModulith.module.Collaboration.domain.event.ListChangedEvent;
import dev.gnad.SpringModulith.module.ScheduleSharing.domain.dto.ScheduleDtos.ScheduleChangedDto;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * /topic/schedules/{ownerId}: the owner and current viewers. Each change to a
 * non-private list sends a content-free "changed" ping, so BUSY_ONLY viewers learn
 * nothing beyond what the day view already shows them.
 */
@Component
public class ScheduleLiveUpdates implements TopicSubscriptionAuthorizer {

    private final ScheduleViewService viewService;
    private final RealtimePublisher realtimePublisher;

    public ScheduleLiveUpdates(ScheduleViewService viewService, RealtimePublisher realtimePublisher) {
        this.viewService = viewService;
        this.realtimePublisher = realtimePublisher;
    }

    @EventListener
    public void onListChanged(ListChangedEvent event) {
        if (event.ownerId() == null || event.isPrivate()) {
            return;
        }
        realtimePublisher.toTopic(
                ScheduleShareService.SCHEDULE_TOPIC_PREFIX + event.ownerId(),
                new ScheduleChangedDto(event.ownerId(), LocalDateTime.now()));
    }

    @Override
    public boolean supports(String destination) {
        return destination.startsWith(ScheduleShareService.SCHEDULE_TOPIC_PREFIX);
    }

    @Override
    public boolean canSubscribe(Integer userId, String destination) {
        String idPart = destination.substring(ScheduleShareService.SCHEDULE_TOPIC_PREFIX.length());
        try {
            return viewService.canView(Integer.valueOf(idPart), userId);
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
