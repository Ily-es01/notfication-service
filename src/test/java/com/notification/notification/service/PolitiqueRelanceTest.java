package com.notification.notification.service;

import com.notification.notification.entity.Notification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PolitiqueRelanceTest {

    private final PolitiqueRelance politique = new PolitiqueRelance("1,5,15");

    private Notification nouvelleNotification() {
        return Notification.builder()
                .id(1L)
                .destinataireId("etu-001")
                .destinataireEmail("etu@eniad.test")
                .canal(Canal.EMAIL)
                .type("RECLAMATION_ACCEPTEE")
                .titre("Réclamation acceptée")
                .message("Consultez votre note dans l'application.")
                .lien("/reclamations/mes-reclamations")
                .statutEnvoi(StatutEnvoi.EN_ATTENTE)
                .tentatives(0)
                .build();
    }

    @Test
    void maxTentativesVautQuatre() {
        assertThat(politique.maxTentatives()).isEqualTo(4);
    }

    @Test
    void echecsSuccessifsPlanifient1Puis5Puis15MinPuisEchecDefinitif() {
        Notification n = nouvelleNotification();
        Instant t0 = Instant.parse("2026-12-20T10:00:00Z");

        politique.enregistrerEchec(n, "SMTP refusé 1", t0);
        assertThat(n.getTentatives()).isEqualTo(1);
        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.EN_ATTENTE);
        assertThat(n.getProchaineTentative()).isEqualTo(t0.plus(Duration.ofMinutes(1)));
        assertThat(n.getDerniereErreur()).isEqualTo("SMTP refusé 1");

        Instant t1 = t0.plus(Duration.ofMinutes(1));
        politique.enregistrerEchec(n, "SMTP refusé 2", t1);
        assertThat(n.getTentatives()).isEqualTo(2);
        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.EN_ATTENTE);
        assertThat(n.getProchaineTentative()).isEqualTo(t1.plus(Duration.ofMinutes(5)));

        Instant t2 = t1.plus(Duration.ofMinutes(5));
        politique.enregistrerEchec(n, "SMTP refusé 3", t2);
        assertThat(n.getTentatives()).isEqualTo(3);
        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.EN_ATTENTE);
        assertThat(n.getProchaineTentative()).isEqualTo(t2.plus(Duration.ofMinutes(15)));

        Instant t3 = t2.plus(Duration.ofMinutes(15));
        politique.enregistrerEchec(n, "SMTP refusé 4", t3);
        assertThat(n.getTentatives()).isEqualTo(4);
        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.ECHEC);
        assertThat(n.getProchaineTentative()).isNull();
        assertThat(n.getDerniereErreur()).isEqualTo("SMTP refusé 4");
    }

    @Test
    void succesApresEchecReinitialiseErreurEtProchaineTentative() {
        Notification n = nouvelleNotification();
        Instant t0 = Instant.parse("2026-12-20T10:00:00Z");

        politique.enregistrerEchec(n, "SMTP arrêté", t0);
        Instant t1 = t0.plus(Duration.ofMinutes(1));
        politique.enregistrerSucces(n, t1);

        assertThat(n.getTentatives()).isEqualTo(2);
        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.ENVOYEE);
        assertThat(n.getDateEnvoi()).isEqualTo(t1);
        assertThat(n.getProchaineTentative()).isNull();
        assertThat(n.getDerniereErreur()).isNull();
    }

    @Test
    void erreurTropLongueEstTronqueeA500Caracteres() {
        Notification n = nouvelleNotification();
        String longue = "x".repeat(700);

        politique.enregistrerEchec(n, longue, Instant.parse("2026-12-20T10:00:00Z"));

        assertThat(n.getDerniereErreur()).hasSize(500);
    }
}
