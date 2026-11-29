package dev.gnad.SpringModulith.common.websocket.presence;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Service;

/**
 * Tells whether a user currently has at least one open WebSocket session.
 * Backed by Spring's SimpUserRegistry, which tracks the connected users of this
 * instance and is always in sync with real connections (no stale entries after
 * a crash). With several instances and a broker relay, Spring's
 * MultiServerUserRegistry shares this information across instances.
 */
@Service
public class PresenceService {

    private final ObjectProvider<SimpUserRegistry> userRegistry;

    public PresenceService(ObjectProvider<SimpUserRegistry> userRegistry) {
        this.userRegistry = userRegistry;
    }

    public boolean isOnline(Integer userId) {
        if (userId == null) {
            return false;
        }
        SimpUserRegistry registry = userRegistry.getIfAvailable();
        return registry != null && registry.getUser(String.valueOf(userId)) != null;
    }
}
