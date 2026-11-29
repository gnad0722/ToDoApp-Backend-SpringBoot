package dev.gnad.SpringModulith.common.websocket.security;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ChannelInterceptor;

/**
 * Drops outgoing /topic messages for sessions whose user no longer has access
 * (removed from a list, schedule share revoked, unfriended or blocked).
 */
public class TopicOutboundInterceptor implements ChannelInterceptor {

    private final TopicAccessGuard topicAccessGuard;

    public TopicOutboundInterceptor(TopicAccessGuard topicAccessGuard) {
        this.topicAccessGuard = topicAccessGuard;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.wrap(message);
        if (accessor.getMessageType() != SimpMessageType.MESSAGE) {
            return message;
        }
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith("/topic/")) {
            return message;
        }
        Integer userId = topicAccessGuard.userOfSession(accessor.getSessionId());
        if (userId == null || !topicAccessGuard.canReceive(userId, destination)) {
            return null;
        }
        return message;
    }
}
