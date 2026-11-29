package dev.gnad.SpringModulith.common.websocket.security;

/**
 * Decides whether a user may receive messages from a /topic destination.
 * Each feature module that publishes to topics provides one implementation.
 */
public interface TopicSubscriptionAuthorizer {

    /** True when this authorizer is responsible for the destination. */
    boolean supports(String destination);

    boolean canSubscribe(Integer userId, String destination);
}
