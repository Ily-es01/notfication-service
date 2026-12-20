package com.notification.notification.service;

import com.notification.common.exception.AccesRefuseException;
import com.notification.common.exception.NotificationIntrouvableException;
import com.notification.common.response.PageDto;
import com.notification.notification.dto.CompteurDto;
import com.notification.notification.dto.NotificationDto;
import com.notification.notification.dto.NotificationEchecDto;
import com.notification.notification.dto.PreferencesDto;
import com.notification.notification.entity.Notification;
import com.notification.notification.entity.PreferenceNotification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.mapper.NotificationMapper;
import com.notification.notification.repository.NotificationRepository;
import com.notification.notification.repository.PreferenceNotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Smoke test de NotificationService : toutes les méthodes publiques, sans base de données. */
@ExtendWith(MockitoExtension.class)
@DisplayName("SMOKE NotificationService")
class NotificationServiceSmokeTest {

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private PreferenceNotificationRepository preferenceRepository;

    private NotificationService service;

    @BeforeEach
    void preparer() {
        service = new NotificationService(notificationRepository, preferenceRepository, new NotificationMapper());
    }

    private static Notification notification(long id, String destinataire) {
        return Notification.builder()
                .id(id)
                .destinataireId(destinataire)
                .destinataireEmail(destinataire + "@exemple.ma")
                .canal(Canal.EMAIL)
                .type("RECLAMATION_ACCEPTEE")
                .titre("Titre " + id)
                .message("Message " + id)
                .lien("/notes")
                .dateCreation(Instant.parse("2026-06-26T16:40:00Z"))
                .build();
    }

    @Test
    @DisplayName("mesNotifications(toutes) : appelle le bon repository et convertit en DTO")
    void mesNotifications_toutes() {
        when(notificationRepository.findByDestinataireIdOrderByDateCreationDesc(eq("u1"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(notification(1, "u1")), PageRequest.of(0, 20), 1));

        PageDto<NotificationDto> page = service.mesNotifications("u1", false, 0, 20);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).titre()).isEqualTo("Titre 1");
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(20);
        verify(notificationRepository, never())
                .findByDestinataireIdAndLueFalseOrderByDateCreationDesc(any(), any());
    }

    @Test
    @DisplayName("mesNotifications(nonLues=true) : appelle le repository des non lues")
    void mesNotifications_nonLues() {
        when(notificationRepository.findByDestinataireIdAndLueFalseOrderByDateCreationDesc(eq("u1"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(notification(2, "u1")), PageRequest.of(0, 20), 1));

        PageDto<NotificationDto> page = service.mesNotifications("u1", true, 0, 20);

        assertThat(page.content()).extracting(NotificationDto::id).containsExactly(2L);
        verify(notificationRepository, never()).findByDestinataireIdOrderByDateCreationDesc(any(), any());
    }

    @Test
    @DisplayName("mesNotifications : la pagination demandée est transmise au repository")
    void mesNotifications_transmetLaPagination() {
        when(notificationRepository.findByDestinataireIdOrderByDateCreationDesc(eq("u1"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.mesNotifications("u1", false, 3, 50);

        ArgumentCaptor<Pageable> capteur = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository).findByDestinataireIdOrderByDateCreationDesc(eq("u1"), capteur.capture());
        assertThat(capteur.getValue().getPageNumber()).isEqualTo(3);
        assertThat(capteur.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    @DisplayName("pagination : page négative -> 0, taille <1 -> 20, taille >100 -> 100")
    void pagination_bornes() {
        assertThat(NotificationService.pagination(-5, 20).getPageNumber()).isZero();
        assertThat(NotificationService.pagination(2, 0).getPageSize()).isEqualTo(20);
        assertThat(NotificationService.pagination(2, -1).getPageSize()).isEqualTo(20);
        assertThat(NotificationService.pagination(0, 500).getPageSize()).isEqualTo(100);
        assertThat(NotificationService.pagination(0, 100).getPageSize()).isEqualTo(100);
        assertThat(NotificationService.pagination(0, 30).getPageSize()).isEqualTo(30);
    }

    @Test
    @DisplayName("compteur : renvoie le nombre de non lues")
    void compteur() {
        when(notificationRepository.countByDestinataireIdAndLueFalse("u1")).thenReturn(3L);

        CompteurDto compteur = service.compteur("u1");

        assertThat(compteur.nonLues()).isEqualTo(3);
    }

    @Test
    @DisplayName("marquerLue : la notification de l'utilisateur passe à lue")
    void marquerLue_ok() {
        Notification n = notification(5, "u1");
        when(notificationRepository.findById(5L)).thenReturn(Optional.of(n));

        service.marquerLue(5L, "u1");

        assertThat(n.isLue()).isTrue();
    }

    @Test
    @DisplayName("marquerLue : notification inexistante -> NotificationIntrouvableException (404)")
    void marquerLue_introuvable() {
        when(notificationRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.marquerLue(999L, "u1"))
                .isInstanceOf(NotificationIntrouvableException.class)
                .hasMessageContaining("999");
    }

    @Test
    @DisplayName("marquerLue : notification d'un autre -> AccesRefuseException (403), non modifiée")
    void marquerLue_autreUtilisateur() {
        Notification n = notification(6, "autre");
        when(notificationRepository.findById(6L)).thenReturn(Optional.of(n));

        assertThatThrownBy(() -> service.marquerLue(6L, "u1")).isInstanceOf(AccesRefuseException.class);
        assertThat(n.isLue()).isFalse();
    }

    @Test
    @DisplayName("marquerToutesLues : délègue au repository avec l'identifiant de l'utilisateur")
    void marquerToutesLues() {
        service.marquerToutesLues("u1");

        verify(notificationRepository).marquerToutesLues("u1");
    }

    @Test
    @DisplayName("modifierPreferences : met à jour la ligne existante")
    void modifierPreferences_existante() {
        PreferenceNotification existante = PreferenceNotification.builder().destinataireId("u1").build();
        when(preferenceRepository.findById("u1")).thenReturn(Optional.of(existante));

        PreferencesDto resultat = service.modifierPreferences("u1", new PreferencesDto(false));

        assertThat(resultat.emailActif()).isFalse();
        assertThat(existante.isEmailActif()).isFalse();
        verify(preferenceRepository).save(existante);
    }

    @Test
    @DisplayName("modifierPreferences : crée la ligne si l'utilisateur n'en a pas")
    void modifierPreferences_nouvelle() {
        when(preferenceRepository.findById("u2")).thenReturn(Optional.empty());

        PreferencesDto resultat = service.modifierPreferences("u2", new PreferencesDto(true));

        ArgumentCaptor<PreferenceNotification> capteur = ArgumentCaptor.forClass(PreferenceNotification.class);
        verify(preferenceRepository).save(capteur.capture());
        assertThat(capteur.getValue().getDestinataireId()).isEqualTo("u2");
        assertThat(capteur.getValue().isEmailActif()).isTrue();
        assertThat(resultat.emailActif()).isTrue();
    }

    @Test
    @DisplayName("emailsEnEchec : ne demande que le statut ECHEC et renvoie la vue scolarité")
    void emailsEnEchec() {
        Notification n = notification(57, "etu-001");
        n.setStatutEnvoi(StatutEnvoi.ECHEC);
        n.setTentatives(4);
        when(notificationRepository.findByStatutEnvoiOrderByDateCreationDesc(eq(StatutEnvoi.ECHEC), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(n), PageRequest.of(0, 20), 1));

        PageDto<NotificationEchecDto> page = service.emailsEnEchec(0, 20);

        assertThat(page.content()).hasSize(1);
        NotificationEchecDto dto = page.content().get(0);
        assertThat(dto.destinataireId()).isEqualTo("etu-001");
        assertThat(dto.destinataireEmail()).isEqualTo("etu-001@exemple.ma");
        assertThat(dto.tentatives()).isEqualTo(4);
        assertThat(dto.statutEnvoi()).isEqualTo(StatutEnvoi.ECHEC);
    }
}
