package com.notification.security;

import com.notification.common.exception.AccesRefuseException;
import com.notification.common.exception.GestionnaireErreurs;
import com.notification.notification.controller.NotificationController;
import com.notification.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests de sécurité de l'API REST (B7b) : la vraie chaîne de filtres (SecurityConfig, convertisseur
 * Keycloak, réponses ProblemDetail) devant le vrai contrôleur de Diae.
 * Le jeton est simulé par un JwtDecoder factice : pas besoin de Keycloak, de MySQL ni de Kafka.
 */
@SpringJUnitWebConfig(SecuriteRestTest.Configuration.class)
class SecuriteRestTest {

    @org.springframework.context.annotation.Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, ProblemDetailSecurityHandlers.class})
    static class Configuration {

        @Bean
        JwtDecoder jwtDecoder() {
            return mock(JwtDecoder.class);
        }

        @Bean
        NotificationService notificationService() {
            return mock(NotificationService.class);
        }

        @Bean
        UtilisateurCourant utilisateurCourant() {
            return new UtilisateurCourantJwt();
        }

        @Bean
        NotificationController notificationController(NotificationService service,
                                                      UtilisateurCourant utilisateur) {
            return new NotificationController(service, utilisateur);
        }

        @Bean
        GestionnaireErreurs gestionnaireErreurs() {
            return new GestionnaireErreurs();
        }
    }

    @Autowired
    private WebApplicationContext contexte;
    @Autowired
    private JwtDecoder decodeur;
    @Autowired
    private NotificationService service;

    private MockMvc mockMvc;

    @BeforeEach
    void preparer() {
        reset(decodeur, service);
        mockMvc = MockMvcBuilders.webAppContextSetup(contexte).apply(springSecurity()).build();
    }

    /** Enregistre un jeton auprès du décodeur factice et renvoie l'en-tête Authorization. */
    private String bearer(String valeur, String sub, String... roles) {
        Jwt jwt = Jwt.withTokenValue(valeur)
                .header("alg", "none")
                .subject(sub)
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .build();
        when(decodeur.decode(valeur)).thenReturn(jwt);
        return "Bearer " + valeur;
    }

    @Test
    void sans_jeton_l_api_repond_401_en_problemdetail() throws Exception {
        mockMvc.perform(get("/api/notifications/moi"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
    }

    @Test
    void avec_un_jeton_invalide_l_api_repond_401() throws Exception {
        when(decodeur.decode("mauvais")).thenThrow(new BadJwtException("jeton invalide"));

        mockMvc.perform(get("/api/notifications/moi").header("Authorization", "Bearer mauvais"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
    }

    @Test
    void le_sub_du_jeton_est_transmis_au_service() throws Exception {
        String entete = bearer("jeton-etudiant", "etu-001", "ETUDIANT");

        mockMvc.perform(get("/api/notifications/moi").header("Authorization", entete))
                .andExpect(status().isOk());

        verify(service).mesNotifications("etu-001", false, 0, 20);
    }

    @Test
    void echecs_sans_jeton_repond_401() throws Exception {
        mockMvc.perform(get("/api/notifications/echecs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
    }

    @Test
    void echecs_sans_le_role_scolarite_repond_403() throws Exception {
        String entete = bearer("jeton-etudiant", "etu-001", "ETUDIANT");

        mockMvc.perform(get("/api/notifications/echecs").header("Authorization", entete))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"));
    }

    @Test
    void echecs_avec_le_role_scolarite_repond_200() throws Exception {
        String entete = bearer("jeton-scolarite", "scol-001", "SCOLARITE");

        mockMvc.perform(get("/api/notifications/echecs").header("Authorization", entete))
                .andExpect(status().isOk());

        verify(service).emailsEnEchec(0, 20);
    }

    @Test
    void marquer_lue_la_notification_d_un_autre_repond_403() throws Exception {
        String entete = bearer("jeton-etudiant", "etu-001", "ETUDIANT");
        doThrow(new AccesRefuseException("Cette notification appartient à un autre utilisateur."))
                .when(service).marquerLue(31L, "etu-001");

        mockMvc.perform(patch("/api/notifications/31/lue").header("Authorization", entete))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"))
                .andExpect(jsonPath("$.detail").value("Cette notification appartient à un autre utilisateur."));
    }

    @Test
    void marquer_lue_sa_propre_notification_repond_204() throws Exception {
        String entete = bearer("jeton-etudiant", "etu-001", "ETUDIANT");

        mockMvc.perform(patch("/api/notifications/31/lue").header("Authorization", entete))
                .andExpect(status().isNoContent());

        verify(service).marquerLue(31L, "etu-001");
    }

    @Test
    void la_sante_du_service_reste_publique() throws Exception {
        // Aucune page /actuator/health dans ce test : 404 (et non 401) prouve que la sécurité laisse passer.
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isNotFound());
    }
}
