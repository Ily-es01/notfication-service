package com.notification.notification.mapper;

import com.notification.notification.dto.NotificationDto;
import com.notification.notification.dto.NotificationEchecDto;
import com.notification.notification.entity.Notification;
import org.springframework.stereotype.Component;

/** Convertit l'entité Notification en DTO renvoyés par l'API. */
@Component
public class NotificationMapper {

    /** Vue de l'utilisateur : sans les informations d'envoi. */
    public NotificationDto versDto(Notification n) {
        return new NotificationDto(
                n.getId(),
                n.getType(),
                n.getTitre(),
                n.getMessage(),
                n.getLien(),
                n.isLue(),
                n.getDateCreation());
    }

    /** Vue de la scolarité : avec le destinataire et le suivi d'envoi. */
    public NotificationEchecDto versEchecDto(Notification n) {
        return new NotificationEchecDto(
                n.getId(),
                n.getDestinataireId(),
                n.getDestinataireEmail(),
                n.getCanal(),
                n.getType(),
                n.getTitre(),
                n.getDateCreation(),
                n.getDateEnvoi(),
                n.getTentatives(),
                n.getStatutEnvoi());
    }
}