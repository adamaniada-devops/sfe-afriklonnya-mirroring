package com.afriklonnya.sfe.dev.backend.configs.securities;

import com.afriklonnya.sfe.dev.backend.services.v1.LicenseAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;

/**
 * Authentifie chaque connexion STOMP à la trame CONNECT grâce au JWT (en-tête {@code Authorization: Bearer ...}).
 * <p>
 * Le même contrôle de licence que l'API REST est appliqué : une licence expirée ferme la connexion.
 * Le principal STOMP sert ensuite à router les notifications vers {@code /user/queue/notifications}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtUtil jwtUtil;
    private final UserDetailsService userDetailsService;
    private final LicenseAccessService licenseAccessService;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || !StompCommand.CONNECT.equals(accessor.getCommand())) {
            return message;
        }

        String header = accessor.getFirstNativeHeader("Authorization");
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new MessagingException("Authentification WebSocket requise (Authorization: Bearer <jwt>)");
        }
        String token = header.substring(BEARER_PREFIX.length());

        try {
            String username = jwtUtil.extractUsername(token);
            UserDetails userDetails = userDetailsService.loadUserByUsername(username);
            if (!jwtUtil.validateToken(token, userDetails)) {
                throw new MessagingException("Jeton WebSocket invalide ou révoqué");
            }
            if (userDetails instanceof CustomUserDetailsService.UserPrincipal principal
                    && principal.getTaxpayerId() != null
                    && !licenseAccessService.hasValidLicense(principal.getTaxpayerId(), principal.getTaxpayerIfu())) {
                throw new MessagingException("Licence invalide : connexion temps réel refusée");
            }
            accessor.setUser(new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities()));
            return message;
        } catch (MessagingException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Connexion WebSocket refusée : {}", e.getMessage());
            throw new MessagingException("Jeton WebSocket invalide", e);
        }
    }
}
