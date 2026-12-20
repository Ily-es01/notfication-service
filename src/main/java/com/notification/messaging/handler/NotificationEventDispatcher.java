package com.notification.messaging.handler;

import com.notification.messaging.event.EventEnvelope;
import com.notification.messaging.event.MessageNotification;
import com.notification.notification.entity.Notification;
import com.notification.notification.entity.PreferenceNotification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.repository.NotificationRepository;
import com.notification.notification.repository.PreferenceNotificationRepository;
import com.notification.notification.service.EnvoiNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Transforme un {@link EventEnvelope} en notifications persistées ({@code EN_ATTENTE}),
 * en respectant les préférences e-mail de chaque utilisateur, puis déclenche l'envoi
 * effectif après le commit SQL afin qu'un SMTP arrêté n'annule jamais l'idempotence.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationEventDispatcher {

    private final DestinataireResolver destinataireResolver;
    private final NotificationRepository notificationRepository;
    private final PreferenceNotificationRepository preferenceRepository;
    private final EnvoiNotificationService envoiNotificationService;

    public void dispatcher(EventEnvelope event) {
        JsonNode payload = event.payload();
        String variante = payload != null ? DestinataireResolver.texte(payload, "variante") : null;
        Optional<MessageNotification> optMessage = MessageNotification.trouver(event.eventType(), variante);
        if (optMessage.isEmpty()) {
            log.warn("Aucun MessageNotification trouvé pour type={} variante={}", event.eventType(), variante);
            return;
        }

        MessageNotification modele = optMessage.get();
        List<DestinataireResolver.Destinataire> destinataires =
                destinataireResolver.resoudre(modele.destinataire(), payload);
        if (destinataires.isEmpty()) {
            log.warn("Aucun destinataire résolu pour événement eventId={} type={}",
                    event.eventId(), event.eventType());
            return;
        }

        Map<String, String> parametres = extraireParametres(payload);
        String messageTexte = modele.message(parametres);

        List<Long> idsACreerEtEnvoyer = new ArrayList<>();
        for (DestinataireResolver.Destinataire destinataire : destinataires) {
            if (modele.dansApplication() && !destinataire.sansCompte()) {
                Notification inApp = notificationRepository.save(Notification.builder()
                        .destinataireId(destinataire.destinataireId())
                        .destinataireEmail(destinataire.email())
                        .canal(Canal.IN_APP)
                        .type(modele.type())
                        .titre(modele.titre())
                        .message(messageTexte)
                        .lien(modele.lien())
                        .statutEnvoi(StatutEnvoi.EN_ATTENTE)
                        .build());
                idsACreerEtEnvoyer.add(inApp.getId());
            }

            if (modele.parEmail() && emailAutorise(destinataire)) {
                Notification email = notificationRepository.save(Notification.builder()
                        .destinataireId(destinataire.destinataireId())
                        .destinataireEmail(destinataire.email())
                        .canal(Canal.EMAIL)
                        .type(modele.type())
                        .titre(modele.titre())
                        .message(messageTexte)
                        .lien(modele.lien())
                        .statutEnvoi(StatutEnvoi.EN_ATTENTE)
                        .build());
                idsACreerEtEnvoyer.add(email.getId());
            }
        }

        declencherEnvoiApresCommit(idsACreerEtEnvoyer);
    }

    private boolean emailAutorise(DestinataireResolver.Destinataire destinataire) {
        if (destinataire.sansCompte()) {
            return true;
        }
        return preferenceRepository.findById(destinataire.destinataireId())
                .map(PreferenceNotification::isEmailActif)
                .orElse(true);
    }

    private void declencherEnvoiApresCommit(List<Long> notificationIds) {
        if (notificationIds.isEmpty()) {
            return;
        }
        Runnable tache = () -> notificationIds.forEach(envoiNotificationService::envoyer);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    tache.run();
                }
            });
        } else {
            tache.run();
        }
    }

    private static Map<String, String> extraireParametres(JsonNode payload) {
        Map<String, String> parametres = new HashMap<>();
        if (payload == null) {
            return parametres;
        }
        String dateLimite = DestinataireResolver.texte(payload, "dateLimite");
        if (dateLimite != null) {
            parametres.put("dateLimite", dateLimite);
        }
        return parametres;
    }
}
