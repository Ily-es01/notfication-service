package com.notification.notification.service;

import com.notification.notification.entity.Notification;
import com.notification.notification.enums.StatutEnvoi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/**
 * Politique de relance des e-mails (tâche A6).
 *
 * <p>Cycle par défaut :
 * <ul>
 *     <li>Tentative 1 (initiale) en échec → relance dans 1 min ({@code EN_ATTENTE})</li>
 *     <li>Tentative 2 en échec → relance dans 5 min ({@code EN_ATTENTE})</li>
 *     <li>Tentative 3 en échec → relance dans 15 min ({@code EN_ATTENTE})</li>
 *     <li>Tentative 4 en échec → échec définitif ({@code ECHEC})</li>
 * </ul>
 */
@Component
public class PolitiqueRelance {

    private static final int LONGUEUR_MAX_ERREUR = 500;

    private final List<Duration> delais;

    public PolitiqueRelance(@Value("${notification.retry.delais-minutes:1,5,15}") String delaisMinutes) {
        this.delais = Arrays.stream(delaisMinutes.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(Long::parseLong)
                .map(Duration::ofMinutes)
                .toList();
    }

    /** Nombre maximal de tentatives totales (1 initiale + nombre de délais de relance). */
    public int maxTentatives() {
        return 1 + delais.size();
    }

    /** Marque la notification comme envoyée avec succès. */
    public void enregistrerSucces(Notification notification, Instant maintenant) {
        notification.setTentatives(notification.getTentatives() + 1);
        notification.setStatutEnvoi(StatutEnvoi.ENVOYEE);
        notification.setDateEnvoi(maintenant);
        notification.setProchaineTentative(null);
        notification.setDerniereErreur(null);
    }

    /**
     * Enregistre un échec d'envoi et planifie la prochaine tentative ou bascule vers {@code ECHEC}.
     */
    public void enregistrerEchec(Notification notification, String erreur, Instant maintenant) {
        int numeroTentative = notification.getTentatives() + 1;
        notification.setTentatives(numeroTentative);
        notification.setDerniereErreur(tronquer(erreur));

        int indexDelai = numeroTentative - 1;
        if (indexDelai < delais.size()) {
            notification.setStatutEnvoi(StatutEnvoi.EN_ATTENTE);
            notification.setProchaineTentative(maintenant.plus(delais.get(indexDelai)));
        } else {
            notification.setStatutEnvoi(StatutEnvoi.ECHEC);
            notification.setProchaineTentative(null);
        }
    }

    private static String tronquer(String message) {
        if (message == null || message.isBlank()) {
            return "Erreur d'envoi inconnue";
        }
        return message.length() <= LONGUEUR_MAX_ERREUR
                ? message
                : message.substring(0, LONGUEUR_MAX_ERREUR);
    }
}
