package dev.gnad.SpringModulith.common.websocket.config;

import dev.gnad.SpringModulith.common.websocket.security.StompAuthChannelInterceptor;
import dev.gnad.SpringModulith.common.websocket.security.TopicAccessGuard;
import dev.gnad.SpringModulith.common.websocket.security.TopicOutboundInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * STOMP over WebSocket at /ws (plain WebSocket) and /ws-sockjs (SockJS fallback for browsers).
 *
 * Client to server:   /app/**            handled by @MessageMapping methods
 * Server to one user: /user/queue/**     chat messages, typing, read receipts, errors
 * Server to many:     /topic/lists/{id}, /topic/schedules/{ownerId}
 *
 * The in-memory simple broker is enough for a single instance. For several
 * instances, replace enableSimpleBroker with enableStompBrokerRelay (RabbitMQ);
 * the client contract stays the same.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final JwtDecoder jwtDecoder;
    private final TopicAccessGuard topicAccessGuard;
    private final String[] allowedOrigins;

    public WebSocketConfig(JwtDecoder jwtDecoder,
                           TopicAccessGuard topicAccessGuard,
                           @Value("${app.websocket.allowed-origins:*}") String[] allowedOrigins) {
        this.jwtDecoder = jwtDecoder;
        this.topicAccessGuard = topicAccessGuard;
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns(allowedOrigins);
        registry.addEndpoint("/ws-sockjs").setAllowedOriginPatterns(allowedOrigins).withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue", "/topic");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new StompAuthChannelInterceptor(jwtDecoder, topicAccessGuard));
    }

    @Override
    public void configureClientOutboundChannel(ChannelRegistration registration) {
        registration.interceptors(new TopicOutboundInterceptor(topicAccessGuard));
    }
}
