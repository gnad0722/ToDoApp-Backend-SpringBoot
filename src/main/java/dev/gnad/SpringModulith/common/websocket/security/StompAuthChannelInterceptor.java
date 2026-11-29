package dev.gnad.SpringModulith.common.websocket.security;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * Inbound STOMP security:
 * - CONNECT must carry "Authorization: Bearer &lt;access token&gt;"; the principal becomes the user id.
 * - SUBSCRIBE is allowed to the user's own /user/queue/** and to /topic/** destinations
 *   that a {@link TopicSubscriptionAuthorizer} grants.
 * - SEND is allowed only to /app/** (clients cannot broadcast to topics or queues).
 */
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private final JwtDecoder jwtDecoder;
    private final TopicAccessGuard topicAccessGuard;

    public StompAuthChannelInterceptor(JwtDecoder jwtDecoder, TopicAccessGuard topicAccessGuard) {
        this.jwtDecoder = jwtDecoder;
        this.topicAccessGuard = topicAccessGuard;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        switch (command) {
            case CONNECT, STOMP -> authenticate(accessor);
            case SUBSCRIBE -> authorizeSubscribe(accessor);
            case SEND -> authorizeSend(accessor);
            case DISCONNECT -> topicAccessGuard.unregisterSession(accessor.getSessionId());
            default -> {
            }
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new MessageDeliveryException("Missing bearer token");
        }
        Jwt jwt;
        try {
            jwt = jwtDecoder.decode(header.substring(7).trim());
        } catch (JwtException e) {
            throw new MessageDeliveryException("Invalid or expired token");
        }
        Number userId = jwt.getClaim("userId");
        if (userId == null) {
            throw new MessageDeliveryException("Invalid token");
        }
        StompPrincipal principal = new StompPrincipal(userId.intValue());
        accessor.setUser(principal);
        topicAccessGuard.registerSession(accessor.getSessionId(), principal.userId());
    }

    private void authorizeSubscribe(StompHeaderAccessor accessor) {
        Integer userId = requireUser(accessor);
        String destination = accessor.getDestination();
        if (destination == null) {
            throw new MessageDeliveryException("Missing destination");
        }
        if (destination.startsWith("/user/queue/")) {
            return;
        }
        if (destination.startsWith("/topic/") && topicAccessGuard.canSubscribe(userId, destination)) {
            return;
        }
        throw new MessageDeliveryException("You cannot subscribe to " + destination);
    }

    private void authorizeSend(StompHeaderAccessor accessor) {
        requireUser(accessor);
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith("/app/")) {
            throw new MessageDeliveryException("Messages can only be sent to /app destinations");
        }
    }

    private Integer requireUser(StompHeaderAccessor accessor) {
        Integer userId = StompPrincipal.userId(accessor.getUser());
        if (userId == null) {
            throw new MessageDeliveryException("Not authenticated");
        }
        return userId;
    }
}
