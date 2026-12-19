package com.notification.websocket.service;

import com.notification.notification.dto.NotificationDto;
import com.notification.notification.entity.Notification;
import com.notification.notification.mapper.NotificationMapper;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.time.Instant;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationPushServiceTest {

    private final SimpMessagingTemplate modele = mock(SimpMessagingTemplate.class);
    private final NotificationMapper mapper = mock(NotificationMapper.class);
    private final NotificationPushService service = new NotificationPushService(modele, mapper);

    private NotificationDto dto() {
        return new NotificationDto(31L, "ResultatsPublies", "Vos notes sont disponibles",
                "Les résultats sont publiés.", "/etudiant/notes", false, Instant.parse("2026-06-23T14:05:00Z"));
    }

    @Test
    void envoyer_pousse_vers_la_file_personnelle_du_destinataire() {
        NotificationDto dto = dto();

        service.envoyer("etu-001", dto);

        verify(modele).convertAndSendToUser("etu-001", "/queue/notifications", dto);
    }

    @Test
    void envoyer_une_entite_la_convertit_puis_l_envoie_a_son_destinataire() {
        Notification notification = mock(Notification.class);
        when(notification.getDestinataireId()).thenReturn("etu-001");
        NotificationDto dto = dto();
        when(mapper.versDto(notification)).thenReturn(dto);

        service.envoyer(notification);

        verify(modele).convertAndSendToUser("etu-001", "/queue/notifications", dto);
    }
}
