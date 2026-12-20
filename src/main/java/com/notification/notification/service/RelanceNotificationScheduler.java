package com.notification.notification.service;

import com.notification.notification.entity.Notification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.repository.NotificationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Planificateur @Scheduled de relance des e-mails en échec temporaire (tâche A6).
 * Traite les notifications {@code EMAIL} dont le statut est {@code EN_ATTENTE}
 * et dont {@code prochaine_tentative <= maintenant}, par lots bornés,
 * sans qu'un échec individuel ne bloque les autres notifications.
 */
@Component
@Slf4j
public class RelanceNotificationScheduler {

    private final NotificationRepository notificationRepository;
    private final EnvoiNotificationService envoiNotificationService;
    private final Clock clock;
    private final int tailleLot;

    public RelanceNotificationScheduler(NotificationRepository notificationRepository,
                                        EnvoiNotificationService envoiNotificationService,
                                        Clock clock,
                                        @Value("${notification.retry.taille-lot:50}") int tailleLot) {
        this.notificationRepository = notificationRepository;
        this.envoiNotificationService = envoiNotificationService;
        this.clock = clock;
        this.tailleLot = Math.max(1, tailleLot);
    }

    @Scheduled(fixedDelayString = "${notification.retry.intervalle-ms:30000}")
    public int relancerEmailsEnAttente() {
        Instant maintenant = clock.instant();
        List<Notification> dues = notificationRepository
                .findByCanalAndStatutEnvoiAndProchaineTentativeLessThanEqualOrderByProchaineTentativeAsc(
                        Canal.EMAIL, StatutEnvoi.EN_ATTENTE, maintenant, PageRequest.of(0, tailleLot));

        if (dues.isEmpty()) {
            return 0;
        }

        log.info("Relance de {} e-mail(s) en attente arrivés à échéance", dues.size());
        int traites = 0;
        for (Notification notification : dues) {
            try {
                envoiNotificationService.tenterEnvoiEmail(notification.getId());
                traites++;
            } catch (RuntimeException ex) {
                log.error("Erreur lors de la relance de la notification id={} — les suivantes continuent",
                        notification.getId(), ex);
            }
        }
        return traites;
    }
}
