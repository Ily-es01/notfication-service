package com.notification.notification.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.notification.common.exception.AccesRefuseException;
import com.notification.common.exception.GestionnaireErreurs;
import com.notification.common.exception.NonAuthentifieException;
import com.notification.common.exception.NotificationIntrouvableException;
import com.notification.common.response.PageDto;
import com.notification.notification.dto.CompteurDto;
import com.notification.notification.dto.NotificationDto;
import com.notification.notification.dto.NotificationEchecDto;
import com.notification.notification.dto.PreferencesDto;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.service.NotificationService;
import com.notification.security.UtilisateurCourant;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Tests de l'API REST (B3 et B4) : le contrôleur et le gestionnaire d'erreurs, sans démarrer Spring.
 * Le service et l'utilisateur courant sont simulés : pas besoin de MySQL, de Kafka ni de jeton JWT.
 * La sécurité (filtres JWT) est testée à part, dans les tests de B2.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationControllerTest {

    private static final String ETUDIANT = "etu-001";

    @Mock
    private NotificationService service;

    @Mock
    private UtilisateurCourant utilisateur;

    private MockMvc mockMvc;

    @BeforeEach
    void preparer() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new NotificationController(service, utilisateur))
                .setControllerAdvice(new GestionnaireErreurs())
                .build();
        given(utilisateur.id()).willReturn(ETUDIANT);
    }

    // ---------- B3 : cas qui réussissent ----------

    @Test
    void mesNotifications_renvoieLaPageAuFormatDesConventions() throws Exception {
        NotificationDto notification = new NotificationDto(31L, "ReclamationAcceptee", "Réclamation acceptée",
                "Votre réclamation sur RECH OPER a été acceptée.", "/reclamations/7", false,
                Instant.parse("2026-06-26T16:40:00Z"));
        given(service.mesNotifications(ETUDIANT, false, 0, 20))
                .willReturn(new PageDto<>(List.of(notification), 1, 1, 0, 20));

        mockMvc.perform(get("/api/notifications/moi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(31))
                .andExpect(jsonPath("$.content[0].titre").value("Réclamation acceptée"))
                .andExpect(jsonPath("$.content[0].lue").value(false))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.number").value(0))
                .andExpect(jsonPath("$.size").value(20));
    }

    @Test
    void compteur_renvoieLeNombreDeNonLues() throws Exception {
        given(service.compteur(ETUDIANT)).willReturn(new CompteurDto(3));

        mockMvc.perform(get("/api/notifications/moi/compteur"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(3));
    }

    @Test
    void marquerLue_renvoie204EtUtiliseLUtilisateurConnecte() throws Exception {
        mockMvc.perform(patch("/api/notifications/5/lue"))
                .andExpect(status().isNoContent());

        verify(service).marquerLue(5L, ETUDIANT);
    }

    @Test
    void modifierPreferences_renvoieLesPreferencesEnregistrees() throws Exception {
        given(service.modifierPreferences(eq(ETUDIANT), any())).willReturn(new PreferencesDto(false));

        mockMvc.perform(put("/api/notifications/moi/preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emailActif\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailActif").value(false));
    }

    // ---------- B4 : erreurs au format ProblemDetail ----------

    @Test
    void marquerLue_notificationInexistante_renvoie404() throws Exception {
        willThrow(new NotificationIntrouvableException(999L)).given(service).marquerLue(999L, ETUDIANT);

        mockMvc.perform(patch("/api/notifications/999/lue"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://gestion.eniad/erreurs/notification-introuvable"))
                .andExpect(jsonPath("$.title").value("Notification introuvable"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Aucune notification avec l'identifiant 999."))
                .andExpect(jsonPath("$.instance").value("/api/notifications/999/lue"))
                .andExpect(jsonPath("$.code").value("NOTIFICATION_INTROUVABLE"));
    }

    @Test
    void marquerLue_notificationDUnAutre_renvoie403() throws Exception {
        willThrow(new AccesRefuseException("Cette notification appartient à un autre utilisateur."))
                .given(service).marquerLue(31L, ETUDIANT);

        mockMvc.perform(patch("/api/notifications/31/lue"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"))
                .andExpect(jsonPath("$.detail").value("Cette notification appartient à un autre utilisateur."));
    }

    @Test
    void marquerLue_identifiantNonNumerique_renvoie400() throws Exception {
        mockMvc.perform(patch("/api/notifications/abc/lue"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUETE_INVALIDE"));
    }

    @Test
    void modifierPreferences_sansEmailActif_renvoie400() throws Exception {
        mockMvc.perform(put("/api/notifications/moi/preferences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUETE_INVALIDE"))
                .andExpect(jsonPath("$.detail").value("Le champ emailActif est obligatoire."));

        verify(service, never()).modifierPreferences(any(), any());
    }

    @Test
    void sansUtilisateurConnecte_renvoie401() throws Exception {
        given(utilisateur.id()).willThrow(new NonAuthentifieException());

        mockMvc.perform(get("/api/notifications/moi"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("NON_AUTHENTIFIE"));
    }

    // ---------- B4 : /echecs réservé à la scolarité ----------

    @Test
    void echecs_sansLeRoleScolarite_renvoie403() throws Exception {
        given(utilisateur.aLeRole("SCOLARITE")).willReturn(false);

        mockMvc.perform(get("/api/notifications/echecs"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCES_REFUSE"));

        verify(service, never()).emailsEnEchec(anyInt(), anyInt());
    }

    @Test
    void echecs_avecLeRoleScolarite_renvoieLesEmailsEnEchec() throws Exception {
        given(utilisateur.aLeRole("SCOLARITE")).willReturn(true);
        NotificationEchecDto echec = new NotificationEchecDto(57L, "etu-001", "etudiant@exemple.ma",
                Canal.EMAIL, "ReclamationAcceptee", "Réclamation acceptée",
                Instant.parse("2026-06-26T16:40:00Z"), Instant.parse("2026-06-26T16:56:00Z"),
                4, StatutEnvoi.ECHEC);
        given(service.emailsEnEchec(0, 20)).willReturn(new PageDto<>(List.of(echec), 1, 1, 0, 20));

        mockMvc.perform(get("/api/notifications/echecs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(57))
                .andExpect(jsonPath("$.content[0].statutEnvoi").value("ECHEC"))
                .andExpect(jsonPath("$.content[0].tentatives").value(4));
    }
}