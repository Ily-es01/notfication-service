package com.notification.websocket.handler;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtChannelInterceptorTest {

    private final JwtDecoder decodeur = mock(JwtDecoder.class);
    private final MessageChannel canal = mock(MessageChannel.class);
    private final JwtChannelInterceptor interceptor = new JwtChannelInterceptor(decodeur);

    private Message<byte[]> message(StompCommand commande, String destination,
                                    String autorisation, boolean avecUtilisateur) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(commande);
        accessor.setLeaveMutable(true);
        if (autorisation != null) {
            accessor.setNativeHeader("Authorization", autorisation);
        }
        if (destination != null) {
            accessor.setDestination(destination);
        }
        if (avecUtilisateur) {
            accessor.setUser(new TestingAuthenticationToken("utilisateur-123", "x"));
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private Jwt jwt(String sub) {
        return Jwt.withTokenValue("abc").header("alg", "none").subject(sub)
                .claims(c -> c.putAll(Map.of("realm_access", Map.of("roles", java.util.List.of("ETUDIANT")))))
                .build();
    }

    @Test
    void connect_avec_jeton_valide_fixe_l_identite_au_sub() {
        when(decodeur.decode("abc")).thenReturn(jwt("utilisateur-123"));
        Message<byte[]> connexion = message(StompCommand.CONNECT, null, "Bearer abc", false);

        interceptor.preSend(connexion, canal);

        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(connexion, StompHeaderAccessor.class);
        assertThat(accessor.getUser()).isNotNull();
        assertThat(accessor.getUser().getName()).isEqualTo("utilisateur-123");
    }

    @Test
    void connect_sans_jeton_est_refuse() {
        Message<byte[]> connexion = message(StompCommand.CONNECT, null, null, false);

        assertThatThrownBy(() -> interceptor.preSend(connexion, canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void connect_avec_jeton_invalide_est_refuse() {
        when(decodeur.decode("mauvais")).thenThrow(new BadJwtException("jeton invalide"));
        Message<byte[]> connexion = message(StompCommand.CONNECT, null, "Bearer mauvais", false);

        assertThatThrownBy(() -> interceptor.preSend(connexion, canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void abonnement_a_la_file_personnelle_est_accepte() {
        Message<byte[]> abonnement =
                message(StompCommand.SUBSCRIBE, "/user/queue/notifications", null, true);

        assertThat(interceptor.preSend(abonnement, canal)).isSameAs(abonnement);
    }

    @Test
    void abonnement_a_une_autre_destination_est_refuse() {
        Message<byte[]> abonnement =
                message(StompCommand.SUBSCRIBE, "/queue/notifications", null, true);

        assertThatThrownBy(() -> interceptor.preSend(abonnement, canal))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void abonnement_sans_utilisateur_est_refuse() {
        Message<byte[]> abonnement =
                message(StompCommand.SUBSCRIBE, "/user/queue/notifications", null, false);

        assertThatThrownBy(() -> interceptor.preSend(abonnement, canal))
                .isInstanceOf(MessageDeliveryException.class);
    }
}
