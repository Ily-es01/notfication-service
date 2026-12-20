package com.notification.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("SMOKE FeignAuthConfig (jeton de service client_credentials)")
class FeignAuthConfigSmokeTest {

    private static final String REGISTRATION_ID = "notification-service";

    private FeignAuthConfig config;
    private ClientRegistrationRepository registrations;

    @BeforeEach
    void preparer() {
        config = new FeignAuthConfig();
        registrations = config.feignClientRegistrations("http://keycloak/token", "notification-service", "secret");
    }

    @Test
    @DisplayName("feignClientRegistrations : enregistrement client_credentials avec la bonne URL de jeton")
    void registrations() {
        ClientRegistration r = registrations.findByRegistrationId(REGISTRATION_ID);

        assertThat(r).isNotNull();
        assertThat(r.getAuthorizationGrantType()).isEqualTo(AuthorizationGrantType.CLIENT_CREDENTIALS);
        assertThat(r.getProviderDetails().getTokenUri()).isEqualTo("http://keycloak/token");
        assertThat(r.getClientId()).isEqualTo("notification-service");
    }

    @Test
    @DisplayName("feignAuthorizedClientService et feignAuthorizedClientManager : construits sans erreur")
    void serviceEtGestionnaire() {
        OAuth2AuthorizedClientService service = config.feignAuthorizedClientService(registrations);

        assertThat(service).isNotNull();
        assertThat(config.feignAuthorizedClientManager(registrations, service)).isNotNull();
    }

    @Test
    @DisplayName("feignJetonInterceptor : ajoute l'en-tête Authorization: Bearer <jeton>")
    void intercepteur_ajouteLeJeton() {
        OAuth2AuthorizedClientManager manager = mock(OAuth2AuthorizedClientManager.class);
        OAuth2AccessToken jeton = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "jeton-service",
                Instant.now(), Instant.now().plusSeconds(300));
        when(manager.authorize(any(OAuth2AuthorizeRequest.class))).thenReturn(
                new OAuth2AuthorizedClient(registrations.findByRegistrationId(REGISTRATION_ID), REGISTRATION_ID, jeton));
        RequestInterceptor intercepteur = config.feignJetonInterceptor(manager);

        RequestTemplate modele = new RequestTemplate();
        intercepteur.apply(modele);

        assertThat(modele.headers().get("Authorization")).containsExactly("Bearer jeton-service");
    }

    @Test
    @DisplayName("feignJetonInterceptor : aucun jeton obtenu -> IllegalStateException")
    void intercepteur_sansJeton() {
        OAuth2AuthorizedClientManager manager = mock(OAuth2AuthorizedClientManager.class);
        when(manager.authorize(any(OAuth2AuthorizeRequest.class))).thenReturn(null);
        RequestInterceptor intercepteur = config.feignJetonInterceptor(manager);

        assertThatThrownBy(() -> intercepteur.apply(new RequestTemplate()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Keycloak");
    }
}
