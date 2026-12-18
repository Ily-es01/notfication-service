package com.notification.notification.mapper;

import com.notification.notification.dto.NotificationDto;
import com.notification.notification.entity.Notification;
import org.springframework.stereotype.Component;

/** Convertit l'entité Notification en DTO renvoyé par l'API. */
@Component
public class NotificationMapper {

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
}