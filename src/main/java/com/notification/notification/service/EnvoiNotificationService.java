package com.notification.notification.service;

import com.notification.email.exception.EnvoiEmailException;
import com.notification.email.service.EmailService;
import com.notification.notification.entity.Notification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.repository.NotificationRepository;
import com.notification.websocket.service.NotificationPushService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Orchestre l'envoi effectif d'une notification persistée (e-mail ou in-app)
 * hors transaction longue, afin qu'un serveur SMTP arrêté ne bloque ni la base
 * ni les autres notifications.
 */
@Service
@Slf4j
public class EnvoiNotificationService {

    private final NotificationRepository notificationRepository;
    private final EmailService emailService;
    private final NotificationPushService pushService;
    private final PolitiqueRelance politiqueRelance;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Autowired
    public EnvoiNotificationService(NotificationRepository notificationRepository,
                                    EmailService emailService,
                                    NotificationPushService pushService,
                                    PolitiqueRelance politiqueRelance,
                                    PlatformTransactionManager transactionManager,
                                    Clock clock) {
        this(notificationRepository, emailService, pushService, politiqueRelance,
                nouvelleTransactionTemplate(transactionManager), clock);
    }

    EnvoiNotificationService(NotificationRepository notificationRepository,
                             EmailService emailService,
                             NotificationPushService pushService,
                             PolitiqueRelance politiqueRelance,
                             TransactionTemplate transactionTemplate,
                             Clock clock) {
        this.notificationRepository = notificationRepository;
        this.emailService = emailService;
        this.pushService = pushService;
        this.politiqueRelance = politiqueRelance;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    private static TransactionTemplate nouvelleTransactionTemplate(PlatformTransactionManager transactionManager) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        // Indispensable : appelé depuis afterCommit(), PROPAGATION_REQUIRED rejoindrait la transaction déjà terminée.
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    /**
     * Envoie une notification selon son canal sans jamais propager l'erreur vers les autres notifications.
     */
    public void envoyer(Long notificationId) {
        Optional<Notification> opt = notificationRepository.findById(notificationId);
        if (opt.isEmpty()) {
            return;
        }
        Notification notification = opt.get();
        if (notification.getCanal() == Canal.EMAIL) {
            tenterEnvoiEmail(notification);
        } else if (notification.getCanal() == Canal.IN_APP) {
            pousserInApp(notification);
        }
    }

    /**
     * Tente l'envoi d'un e-mail {@code EN_ATTENTE}.
     * En cas d'échec, planifie la prochaine relance (1, 5, 15 min) ou bascule en {@code ECHEC}.
     */
    public void tenterEnvoiEmail(Long notificationId) {
        notificationRepository.findById(notificationId).ifPresent(this::tenterEnvoiEmail);
    }

    private void tenterEnvoiEmail(Notification snapshot) {
        if (snapshot.getCanal() != Canal.EMAIL || snapshot.getStatutEnvoi() != StatutEnvoi.EN_ATTENTE) {
            return;
        }

        String destinataire = snapshot.getDestinataireEmail();
        if (destinataire == null || destinataire.isBlank()) {
            enregistrerEchec(snapshot.getId(), "Adresse e-mail du destinataire absente");
            return;
        }

        try {
            emailService.envoyerNotification(
                    destinataire,
                    snapshot.getTitre(),
                    snapshot.getMessage(),
                    snapshot.getLien());
            enregistrerSucces(snapshot.getId());
        } catch (EnvoiEmailException ex) {
            String detail = causeLisible(ex);
            log.warn("Échec d'envoi e-mail pour notification id={} : {}", snapshot.getId(), detail);
            enregistrerEchec(snapshot.getId(), detail);
        } catch (RuntimeException ex) {
            log.error("Erreur inattendue lors de l'envoi e-mail notification id={}", snapshot.getId(), ex);
            enregistrerEchec(snapshot.getId(), ex.getMessage());
        }
    }

    private void pousserInApp(Notification snapshot) {
        if (snapshot.getStatutEnvoi() != StatutEnvoi.EN_ATTENTE) {
            return;
        }
        try {
            pushService.envoyer(snapshot);
            enregistrerSucces(snapshot.getId());
        } catch (RuntimeException ex) {
            log.warn("Échec du push WebSocket pour notification id={} : {}", snapshot.getId(), ex.getMessage());
            enregistrerEchec(snapshot.getId(), ex.getMessage());
        }
    }

    private void enregistrerSucces(Long id) {
        Instant maintenant = clock.instant();
        transactionTemplate.executeWithoutResult(status ->
                notificationRepository.findById(id).ifPresent(n -> {
                    politiqueRelance.enregistrerSucces(n, maintenant);
                    notificationRepository.save(n);
                }));
    }

    private void enregistrerEchec(Long id, String erreur) {
        Instant maintenant = clock.instant();
        transactionTemplate.executeWithoutResult(status ->
                notificationRepository.findById(id).ifPresent(n -> {
                    politiqueRelance.enregistrerEchec(n, erreur, maintenant);
                    notificationRepository.save(n);
                    if (n.getStatutEnvoi() == StatutEnvoi.ECHEC) {
                        log.error("Notification id={} passée définitivement en ECHEC après {} tentatives",
                                n.getId(), n.getTentatives());
                    } else {
                        log.info("Notification id={} replanifiée (tentative {}/{}) à {}",
                                n.getId(), n.getTentatives(), politiqueRelance.maxTentatives(),
                                n.getProchaineTentative());
                    }
                }));
    }

    private static String causeLisible(Throwable ex) {
        Throwable cause = ex.getCause();
        if (cause != null && cause.getMessage() != null && !cause.getMessage().isBlank()) {
            return ex.getMessage() + " (" + cause.getMessage() + ")";
        }
        return ex.getMessage();
    }
}
