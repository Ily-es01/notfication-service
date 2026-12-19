package com.notification.messaging.event;

import com.notification.notification.enums.Canal;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class MessageNotificationTest {

    @Test
    void couvreLes9EvenementsDeLaFiche() {
        Set<String> evenements = Arrays.stream(MessageNotification.values())
                .map(MessageNotification::evenement)
                .collect(Collectors.toSet());

        assertThat(evenements).containsExactlyInAnyOrder(
                "DecisionAdmission", "FiliereAffectee", "ResultatsPublies",
                "ReclamationDeposee", "ReclamationAcceptee", "ReclamationRejetee",
                "NoteModifiee", "RedoublantsArretes", "AlerteEchecS9");
        assertThat(MessageNotification.values()).hasSize(10);
    }

    @Test
    void reclamationDeposeeVaALEnseignantParEmailEtDansLApplication() {
        MessageNotification m = MessageNotification.trouver("ReclamationDeposee").orElseThrow();

        assertThat(m.destinataire()).isEqualTo(DestinataireCible.ENSEIGNANT_RESPONSABLE);
        assertThat(m.canaux()).containsExactlyInAnyOrder(Canal.EMAIL, Canal.IN_APP);
        assertThat(m.titre()).isEqualTo("Nouvelle réclamation sur un de vos éléments");
    }

    @Test
    void decisionAdmissionEstEnvoyeeParEmailSeulement() {
        MessageNotification m = MessageNotification.trouver("DecisionAdmission").orElseThrow();

        assertThat(m.destinataire()).isEqualTo(DestinataireCible.CANDIDAT);
        assertThat(m.canaux()).containsExactly(Canal.EMAIL);
        assertThat(m.dansApplication()).isFalse();
    }

    @Test
    void noteModifieeResteDansLApplication() {
        MessageNotification m = MessageNotification.trouver("NoteModifiee").orElseThrow();

        assertThat(m.canaux()).containsExactly(Canal.IN_APP);
        assertThat(m.parEmail()).isFalse();
    }

    @Test
    void laVarianteChoisitLeMessageDesResultatsPublies() {
        assertThat(MessageNotification.trouver("ResultatsPublies", "PROVISOIRE"))
                .contains(MessageNotification.RESULTATS_PUBLIES_PROVISOIRES);
        assertThat(MessageNotification.trouver("ResultatsPublies", "definitif"))
                .contains(MessageNotification.RESULTATS_PUBLIES_DEFINITIFS);
        assertThat(MessageNotification.RESULTATS_PUBLIES_DEFINITIFS.canaux())
                .containsExactly(Canal.IN_APP);
    }

    @Test
    void leMessageProvisoireInsereLaDateLimite() {
        String texte = MessageNotification.RESULTATS_PUBLIES_PROVISOIRES
                .message(Map.of("dateLimite", "30/01/2027"));

        assertThat(texte).contains("30/01/2027").doesNotContain("{");
    }

    @Test
    void evenementInconnuOuVarianteManquanteDonneVide() {
        assertThat(MessageNotification.trouver("Bidon")).isEmpty();
        assertThat(MessageNotification.trouver("ResultatsPublies")).isEmpty();
    }

    @Test
    void chaqueMessageEstCompletEtSonTypeTientEnBase() {
        for (MessageNotification m : MessageNotification.values()) {
            assertThat(m.titre()).isNotBlank();
            assertThat(m.modeleMessage()).isNotBlank();
            assertThat(m.lien()).startsWith("/");
            assertThat(m.type().length()).isLessThanOrEqualTo(60); // colonne type VARCHAR(60)
        }
    }
}