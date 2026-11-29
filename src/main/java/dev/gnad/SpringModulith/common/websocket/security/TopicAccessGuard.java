package dev.gnad.SpringModulith.common.websocket.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Checks topic access on SUBSCRIBE and again on every outgoing message, so a
 * removed member or a revoked viewer stops receiving updates. Results are cached
 * for 60 seconds per (user, destination) to keep the per-message check cheap;
 * {@link #invalidate(String)} drops them at once when access changes.
 */
@Component
public class TopicAccessGuard {

    private static final long CACHE_MILLIS = 60_000;
    private static final int MAX_ENTRIES = 50_000;

    private final ObjectProvider<TopicSubscriptionAuthorizer> authorizers;
    private final Map<String, CachedDecision> cache = new ConcurrentHashMap<>();
    private final Map<String, Integer> sessionUsers = new ConcurrentHashMap<>();

    public TopicAccessGuard(ObjectProvider<TopicSubscriptionAuthorizer> authorizers) {
        this.authorizers = authorizers;
    }

    public boolean canSubscribe(Integer userId, String destination) {
        if (userId == null || destination == null) {
            return false;
        }
        for (TopicSubscriptionAuthorizer authorizer : authorizers) {
            if (authorizer.supports(destination)) {
                boolean allowed;
                try {
                    allowed = authorizer.canSubscribe(userId, destination);
                } catch (RuntimeException e) {
                    allowed = false;
                }
                remember(userId, destination, allowed);
                return allowed;
            }
        }
        return false;
    }

    /** Cached variant used for outgoing messages. */
    public boolean canReceive(Integer userId, String destination) {
        CachedDecision cached = cache.get(key(userId, destination));
        if (cached != null && cached.expiresAt() > System.currentTimeMillis()) {
            return cached.allowed();
        }
        return canSubscribe(userId, destination);
    }

    public void registerSession(String sessionId, Integer userId) {
        if (sessionId != null && userId != null) {
            sessionUsers.put(sessionId, userId);
        }
    }

    public void unregisterSession(String sessionId) {
        if (sessionId != null) {
            sessionUsers.remove(sessionId);
        }
    }

    public Integer userOfSession(String sessionId) {
        return sessionId == null ? null : sessionUsers.get(sessionId);
    }

    /** Drops cached decisions for a destination, e.g. right after a member is removed. */
    public void invalidate(String destination) {
        String suffix = "|" + destination;
        cache.keySet().removeIf(key -> key.endsWith(suffix));
    }

    private void remember(Integer userId, String destination, boolean allowed) {
        if (cache.size() > MAX_ENTRIES) {
            long now = System.currentTimeMillis();
            cache.values().removeIf(decision -> decision.expiresAt() <= now);
            if (cache.size() > MAX_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key(userId, destination),
                new CachedDecision(allowed, System.currentTimeMillis() + CACHE_MILLIS));
    }

    private static String key(Integer userId, String destination) {
        return userId + "|" + destination;
    }

    private record CachedDecision(boolean allowed, long expiresAt) {
    }
}
