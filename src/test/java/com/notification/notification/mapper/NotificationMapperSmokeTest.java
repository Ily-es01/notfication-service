package com.notification.notification.mapper;

import com.notification.notification.dto.NotificationDto;
import com.notification.notification.dto.NotificationEchecDto;
import com.notification.notification.entity.Notification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SMOKE NotificationMapper")
class NotificationMapperSmokeTest {

    private final NotificationMapper mapper = new NotificationMapper();

    private static Notification exemple() {
        return Notification.builder()
                .id(31L)
                .destinataireId("etu-001")
                .destinataireEmail("etu@exemple.ma")
                .canal(Canal.EMAIL)
                .type("RECLAMATION_ACCEPTEE")
                .titre("Réclamation acceptée")
                .message("Votre note a été mise à jour.")
                .lien("/reclamations/7")
                .lue(true)
                .dateCreation(Instant.parse("2026-06-26T16:40:00Z"))
                .dateEnvoi(Instant.parse("2026-06-26T16:56:00Z"))
                .statutEnvoi(StatutEnvoi.ECHEC)
                .tentatives(4)
                .build();
    }

    @Test
    @DisplayName("versDto : recopie les champs visibles par l'utilisateur")
    void versDto() {
        NotificationDto dto = mapper.versDto(exemple());

        assertThat(dto.id()).isEqualTo(31L);
        assertThat(dto.type()).isEqualTo("RECLAMATION_ACCEPTEE");
        assertThat(dto.titre()).isEqualTo("Réclamation acceptée");
        assertThat(dto.message()).isEqualTo("Votre note a été mise à jour.");
        assertThat(dto.lien()).isEqualTo("/reclamations/7");
        assertThat(dto.lue()).isTrue();
        assertThat(dto.dateCreation()).isEqualTo(Instant.parse("2026-06-26T16:40:00Z"));
    }

    @Test
    @DisplayName("versEchecDto : ajoute destinataire, canal et suivi d'envoi")
    void versEchecDto() {
        NotificationEchecDto dto = mapper.versEchecDto(exemple());

        assertThat(dto.id()).isEqualTo(31L);
        assertThat(dto.destinataireId()).isEqualTo("etu-001");
        assertThat(dto.destinataireEmail()).isEqualTo("etu@exemple.ma");
        assertThat(dto.canal()).isEqualTo(Canal.EMAIL);
        assertThat(dto.dateEnvoi()).isEqualTo(Instant.parse("2026-06-26T16:56:00Z"));
        assertThat(dto.tentatives()).isEqualTo(4);
        assertThat(dto.statutEnvoi()).isEqualTo(StatutEnvoi.ECHEC);
    }
}
