package com.notification.notification.entity;

import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** Valeurs par défaut et rappels @PrePersist des entités (sans base de données). */
@DisplayName("SMOKE Entités JPA et énumérations")
class EntitesSmokeTest {

    @Test
    @DisplayName("Notification : valeurs par défaut du builder")
    void notification_valeursParDefaut() {
        Notification n = Notification.builder().destinataireId("u1").build();

        assertThat(n.isLue()).isFalse();
        assertThat(n.getTentatives()).isZero();
        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.EN_ATTENTE);
        assertThat(n.getDateCreation()).isNull();
    }

    @Test
    @DisplayName("Notification : @PrePersist remplit dateCreation sans écraser une valeur existante")
    void notification_prePersist() {
        Notification n = Notification.builder().destinataireId("u1").build();
        n.avantCreation();
        Instant premiere = n.getDateCreation();
        assertThat(premiere).isNotNull();

        n.avantCreation();
        assertThat(n.getDateCreation()).isEqualTo(premiere);

        Instant fixe = Instant.parse("2026-01-01T00:00:00Z");
        Notification avecDate = Notification.builder().dateCreation(fixe).build();
        avecDate.avantCreation();
        assertThat(avecDate.getDateCreation()).isEqualTo(fixe);
    }

    @Test
    @DisplayName("EvenementTraite : constructeur(eventId) et @PrePersist")
    void evenementTraite() {
        EvenementTraite e = new EvenementTraite("evt-1");
        assertThat(e.getEventId()).isEqualTo("evt-1");
        assertThat(e.getDateTraitement()).isNull();

        e.avantCreation();
        assertThat(e.getDateTraitement()).isNotNull();

        Instant fixe = Instant.parse("2026-01-01T00:00:00Z");
        e.setDateTraitement(fixe);
        e.avantCreation();
        assertThat(e.getDateTraitement()).isEqualTo(fixe);
    }

    @Test
    @DisplayName("PreferenceNotification : e-mail actif par défaut")
    void preference_emailActifParDefaut() {
        assertThat(PreferenceNotification.builder().destinataireId("u1").build().isEmailActif()).isTrue();
    }

    @Test
    @DisplayName("Enums : valeurs attendues par les contraintes CHECK de la base")
    void enums() {
        assertThat(Canal.values()).extracting(Enum::name).containsExactlyInAnyOrder("EMAIL", "IN_APP");
        assertThat(StatutEnvoi.values()).extracting(Enum::name)
                .containsExactlyInAnyOrder("EN_ATTENTE", "ENVOYEE", "ECHEC");
    }
}
