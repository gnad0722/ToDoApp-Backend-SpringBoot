package dev.gnad.SpringModulith.common.websocket.publisher;

import dev.gnad.SpringModulith.common.transaction.AfterCommit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * Sends WebSocket messages after the surrounding transaction commits.
 * A failure is logged and never breaks the business operation.
 */
@Component
public class RealtimePublisher {

    private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);

    private final ObjectProvider<SimpMessagingTemplate> template;

    public RealtimePublisher(ObjectProvider<SimpMessagingTemplate> template) {
        this.template = template;
    }

    /** Client queue for {@link #sync(Integer, SyncScope, String)} pings. */
    public static final String SYNC_QUEUE = "/queue/sync";

    /** Payload of a sync ping. {@code type} is optional detail, e.g. the notification type. */
    public record SyncDto(SyncScope scope, String type) {
    }

    /**
     * Tells the user's open tabs that some of their data changed on the server,
     * so they fetch it again (sent after commit, like every push).
     */
    public void sync(Integer userId, SyncScope scope, String type) {
        if (userId != null) {
            toUser(userId, SYNC_QUEUE, new SyncDto(scope, type));
        }
    }

    public void sync(Integer userId, SyncScope scope) {
        sync(userId, scope, null);
    }

    public void toUser(Integer userId, String queue, Object payload) {
        AfterCommit.run(() -> {
            try {
                template.getObject().convertAndSendToUser(String.valueOf(userId), queue, payload);
            } catch (Exception e) {
                log.warn("WebSocket send to user {} on {} failed: {}", userId, queue, e.getMessage());
            }
        });
    }

    public void toTopic(String destination, Object payload) {
        AfterCommit.run(() -> {
            try {
                template.getObject().convertAndSend(destination, payload);
            } catch (Exception e) {
                log.warn("WebSocket send to {} failed: {}", destination, e.getMessage());
            }
        });
    }
}
