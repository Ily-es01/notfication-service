package com.notification.websocket.handler;

import com.notification.security.KeycloakJwtConverter;
import lombok.RequiredArgsConstructor;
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
import org.springframework.stereotype.Component;

/**
 * Vérifie le jeton JWT Keycloak au CONNECT STOMP (en-tête "Authorization: Bearer ...").
 * - jeton absent, invalide ou expiré : la connexion est refusée (trame ERROR) ;
 * - jeton valide : l'identité de la connexion est le "sub" du jeton ;
 * - abonnement : seule la file personnelle /user/queue/notifications est permise.
 */
@Component
@RequiredArgsConstructor
public class JwtChannelInterceptor implements ChannelInterceptor {

    static final String FILE_PERSONNELLE = "/user/queue/notifications";
    private static final String PREFIXE_BEARER = "Bearer ";

    private final JwtDecoder jwtDecoder;
    private final KeycloakJwtConverter convertisseur = new KeycloakJwtConverter();

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel canal) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (StompCommand.CONNECT.equals(accessor.getCommand())) {
            authentifier(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
            verifierAbonnement(accessor);
        }
        return message;
    }

    private void authentifier(StompHeaderAccessor accessor) {
        String entete = accessor.getFirstNativeHeader("Authorization");
        if (entete == null || !entete.startsWith(PREFIXE_BEARER)) {
            throw new MessageDeliveryException("Jeton absent : connexion refusée.");
        }
        try {
            Jwt jwt = jwtDecoder.decode(entete.substring(PREFIXE_BEARER.length()));
            accessor.setUser(convertisseur.convert(jwt));
        } catch (JwtException e) {
            throw new MessageDeliveryException("Jeton invalide ou expiré : connexion refusée.");
        }
    }

    private void verifierAbonnement(StompHeaderAccessor accessor) {
        if (accessor.getUser() == null || !FILE_PERSONNELLE.equals(accessor.getDestination())) {
            throw new MessageDeliveryException("Abonnement refusé.");
        }
    }
}
