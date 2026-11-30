package dev.gnad.SpringModulith.common.websocket.presence;

import dev.gnad.SpringModulith.common.websocket.security.StompPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns WebSocket connects and disconnects into {@link PresenceChangedEvent}s.
 * It keeps its own count of open sessions per user, so it knows exactly when a
 * user goes from 0 to 1 session (online) or from 1 to 0 (offline), without
 * depending on when SimpUserRegistry processes the same events.
 * A disconnect can be reported more than once for a session; the set of
 * session ids makes that harmless.
 */
@Component
public class PresenceTracker {

    private static final Logger log = LoggerFactory.getLogger(PresenceTracker.class);

    private final Map<Integer, Set<String>> sessionsByUser = new ConcurrentHashMap<>();
    private final ApplicationEventPublisher eventPublisher;

    public PresenceTracker(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        Integer userId = StompPrincipal.userId(event.getUser());
        String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        if (userId == null || sessionId == null) {
            return;
        }
        boolean[] cameOnline = {false};
        sessionsByUser.compute(userId, (id, sessions) -> {
            Set<String> set = sessions != null ? sessions : ConcurrentHashMap.newKeySet();
            cameOnline[0] = set.isEmpty();
            set.add(sessionId);
            return set;
        });
        if (cameOnline[0]) {
            publish(userId, true);
        }
    }

    @EventListener
    public void onDisconnected(SessionDisconnectEvent event) {
        Integer userId = StompPrincipal.userId(event.getUser());
        String sessionId = event.getSessionId();
        if (userId == null || sessionId == null) {
            return;
        }
        boolean[] wentOffline = {false};
        sessionsByUser.computeIfPresent(userId, (id, sessions) -> {
            if (sessions.remove(sessionId) && sessions.isEmpty()) {
                wentOffline[0] = true;
                return null;
            }
            return sessions.isEmpty() ? null : sessions;
        });
        if (wentOffline[0]) {
            publish(userId, false);
        }
    }

    private void publish(Integer userId, boolean online) {
        try {
            eventPublisher.publishEvent(new PresenceChangedEvent(userId, online));
        } catch (Exception e) {
            // Presence is best effort: never break the WebSocket connect/disconnect.
            log.warn("Presence update for user {} failed: {}", userId, e.getMessage());
        }
    }
}
