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
