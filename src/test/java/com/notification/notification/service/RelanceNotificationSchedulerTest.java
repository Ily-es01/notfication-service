package com.notification.notification.service;

import com.notification.notification.entity.Notification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RelanceNotificationSchedulerTest {

    @Test
    void unEchecSurLaPremiereNotificationNeBloquePasLesAutres() {
        Instant maintenant = Instant.parse("2026-12-20T10:05:00Z");
        Clock clock = Clock.fixed(maintenant, ZoneOffset.UTC);
        NotificationRepository repository = mock(NotificationRepository.class);
        EnvoiNotificationService envoiService = mock(EnvoiNotificationService.class);

        Notification n1 = Notification.builder().id(10L).canal(Canal.EMAIL).statutEnvoi(StatutEnvoi.EN_ATTENTE).build();
        Notification n2 = Notification.builder().id(20L).canal(Canal.EMAIL).statutEnvoi(StatutEnvoi.EN_ATTENTE).build();

        when(repository.findByCanalAndStatutEnvoiAndProchaineTentativeLessThanEqualOrderByProchaineTentativeAsc(
                Canal.EMAIL, StatutEnvoi.EN_ATTENTE, maintenant, PageRequest.of(0, 50)))
                .thenReturn(List.of(n1, n2));

        doThrow(new RuntimeException("panne temporaire")).when(envoiService).tenterEnvoiEmail(10L);

        RelanceNotificationScheduler scheduler = new RelanceNotificationScheduler(repository, envoiService, clock, 50);
        int traites = scheduler.relancerEmailsEnAttente();

        verify(envoiService).tenterEnvoiEmail(10L);
        verify(envoiService).tenterEnvoiEmail(20L);
        assertThat(traites).isEqualTo(1);
    }

    @Test
    void aucunEmailDuNeDeclencheAucunEnvoi() {
        Instant maintenant = Instant.parse("2026-12-20T10:05:00Z");
        Clock clock = Clock.fixed(maintenant, ZoneOffset.UTC);
        NotificationRepository repository = mock(NotificationRepository.class);
        EnvoiNotificationService envoiService = mock(EnvoiNotificationService.class);

        when(repository.findByCanalAndStatutEnvoiAndProchaineTentativeLessThanEqualOrderByProchaineTentativeAsc(
                Canal.EMAIL, StatutEnvoi.EN_ATTENTE, maintenant, PageRequest.of(0, 50)))
                .thenReturn(List.of());

        RelanceNotificationScheduler scheduler = new RelanceNotificationScheduler(repository, envoiService, clock, 50);

        assertThat(scheduler.relancerEmailsEnAttente()).isZero();
    }
}
