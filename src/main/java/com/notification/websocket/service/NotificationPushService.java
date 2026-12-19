package com.notification.websocket.service;

import com.notification.notification.dto.NotificationDto;
import com.notification.notification.entity.Notification;
import com.notification.notification.mapper.NotificationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * Pousse une notification en direct vers la file personnelle de son destinataire
 * (/user/queue/notifications). Le destinataire est identifié par son "sub" Keycloak.
 */
@Service
@RequiredArgsConstructor
public class NotificationPushService {

    static final String DESTINATION = "/queue/notifications";

    private final SimpMessagingTemplate messagingTemplate;
    private final NotificationMapper mapper;

    /** À appeler après l'enregistrement d'une notification en base. */
    public void envoyer(Notification notification) {
        envoyer(notification.getDestinataireId(), mapper.versDto(notification));
    }

    public void envoyer(String destinataireId, NotificationDto notification) {
        messagingTemplate.convertAndSendToUser(destinataireId, DESTINATION, notification);
    }
}
