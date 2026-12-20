package com.notification.notification.service;

import com.notification.email.exception.EnvoiEmailException;
import com.notification.email.service.EmailService;
import com.notification.notification.entity.Notification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.repository.NotificationRepository;
import com.notification.websocket.service.NotificationPushService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EnvoiNotificationServiceTest {

    private final Instant maintenant = Instant.parse("2026-12-20T10:00:00Z");
    private NotificationRepository repository;
    private EmailService emailService;
    private NotificationPushService pushService;
    private EnvoiNotificationService service;

    @BeforeEach
    void setup() {
        repository = mock(NotificationRepository.class);
        emailService = mock(EmailService.class);
        pushService = mock(NotificationPushService.class);
        TransactionTemplate tx = mock(TransactionTemplate.class);
        doAnswer(invocation -> {
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(mock(TransactionStatus.class));
            return null;
        }).when(tx).executeWithoutResult(any());

        service = new EnvoiNotificationService(
                repository,
                emailService,
                pushService,
                new PolitiqueRelance("1,5,15"),
                tx,
                Clock.fixed(maintenant, ZoneOffset.UTC));
    }

    @Test
    void envoiEmailReussiPasseEnEnvoyee() {
        Notification n = Notification.builder()
                .id(1L).destinataireId("etu-1").destinataireEmail("etu@eniad.test")
                .canal(Canal.EMAIL).type("NOTE").titre("Titre").message("Msg").lien("/notes")
                .statutEnvoi(StatutEnvoi.EN_ATTENTE).tentatives(0).build();
        when(repository.findById(1L)).thenReturn(Optional.of(n));

        service.tenterEnvoiEmail(1L);

        verify(emailService).envoyerNotification("etu@eniad.test", "Titre", "Msg", "/notes");
        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.ENVOYEE);
        assertThat(n.getTentatives()).isEqualTo(1);
        assertThat(n.getDateEnvoi()).isEqualTo(maintenant);
    }

    @Test
    void echecSmtpReplanifieA1MinSansLeverDException() {
        Notification n = Notification.builder()
                .id(2L).destinataireId("etu-1").destinataireEmail("etu@eniad.test")
                .canal(Canal.EMAIL).type("NOTE").titre("Titre").message("Msg").lien("/notes")
                .statutEnvoi(StatutEnvoi.EN_ATTENTE).tentatives(0).build();
        when(repository.findById(2L)).thenReturn(Optional.of(n));
        doThrow(new EnvoiEmailException("etu@eniad.test", new RuntimeException("Connection refused")))
                .when(emailService).envoyerNotification("etu@eniad.test", "Titre", "Msg", "/notes");

        service.tenterEnvoiEmail(2L);

        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.EN_ATTENTE);
        assertThat(n.getTentatives()).isEqualTo(1);
        assertThat(n.getProchaineTentative()).isEqualTo(maintenant.plus(Duration.ofMinutes(1)));
        assertThat(n.getDerniereErreur()).contains("Connection refused");
    }

    @Test
    void notificationInAppEstPousseeParWebSocketEtMarqueeEnvoyee() {
        Notification n = Notification.builder()
                .id(3L).destinataireId("etu-1").canal(Canal.IN_APP).type("NOTE_MODIFIEE")
                .titre("Titre").message("Msg").lien("/notes")
                .statutEnvoi(StatutEnvoi.EN_ATTENTE).tentatives(0).build();
        when(repository.findById(3L)).thenReturn(Optional.of(n));

        service.envoyer(3L);

        verify(pushService).envoyer(n);
        assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.ENVOYEE);
        assertThat(n.getDateEnvoi()).isEqualTo(maintenant);
    }
}
