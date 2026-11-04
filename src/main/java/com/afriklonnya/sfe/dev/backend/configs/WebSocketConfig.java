package com.afriklonnya.sfe.dev.backend.configs;

import com.afriklonnya.sfe.dev.backend.configs.securities.WebSocketAuthInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Canal temps réel STOMP sur WebSocket.
 * <ul>
 *   <li>Handshake : {@code /ws} (natif, ou SockJS si nécessaire côté client)</li>
 *   <li>Authentification : JWT dans la trame CONNECT, voir {@link WebSocketAuthInterceptor}</li>
 *   <li>Notifications personnelles : {@code /user/queue/notifications}</li>
 * </ul>
 * Le broker en mémoire suppose une instance unique ; en cas de scale-out, brancher un relais
 * STOMP (RabbitMQ/ActiveMQ). Les notifications restent persistées et relisibles via REST.
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final WebSocketAuthInterceptor authInterceptor;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue", "/topic");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns("*");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }
}
