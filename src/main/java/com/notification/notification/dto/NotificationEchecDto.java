package com.notification.notification.dto;

import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import java.time.Instant;

/** Un e-mail que le service n'a pas réussi à envoyer (schéma NotificationEchec du contrat). */
public record NotificationEchecDto(
        Long id,
        String destinataireId,
        String destinataireEmail,
        Canal canal,
        String type,
        String titre,
        Instant dateCreation,
        Instant dateEnvoi,
        int tentatives,
        StatutEnvoi statutEnvoi
) {
}