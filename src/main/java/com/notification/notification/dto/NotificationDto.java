package com.notification.notification.dto;

import java.time.Instant;

/** Une notification telle que l'utilisateur la voit (schéma Notification du contrat). */
public record NotificationDto(
        Long id,
        String type,
        String titre,
        String message,
        String lien,
        boolean lue,
        Instant dateCreation
) {
}