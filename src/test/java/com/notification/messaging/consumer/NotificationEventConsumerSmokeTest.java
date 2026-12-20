package com.notification.messaging.consumer;

import com.notification.messaging.event.EventEnvelope;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Le consommateur Kafka sans broker : on lui passe directement le texte JSON du message. */
@DisplayName("SMOKE NotificationEventConsumer (désérialisation JSON)")
class NotificationEventConsumerSmokeTest {

    private IdempotentEventProcessor processor;
    private NotificationEventConsumer consumer;

    @BeforeEach
    void preparer() {
        processor = mock(IdempotentEventProcessor.class);
        consumer = new NotificationEventConsumer(JsonMapper.builder().build(), processor);
    }

    @Test
    @DisplayName("JSON valide : l'enveloppe est reconstruite et transmise au processeur")
    void jsonValide() {
        consumer.onMessage("""
                {"eventId":"evt-1","eventType":"ReclamationDeposee",
                 "occurredAt":"2026-06-26T16:40:00Z","payload":{"reclamationId":7}}""");

        ArgumentCaptor<EventEnvelope> capteur = ArgumentCaptor.forClass(EventEnvelope.class);
        verify(processor).process(capteur.capture());
        EventEnvelope e = capteur.getValue();
        assertThat(e.eventId()).isEqualTo("evt-1");
        assertThat(e.eventType()).isEqualTo("ReclamationDeposee");
        assertThat(e.occurredAt()).isEqualTo(Instant.parse("2026-06-26T16:40:00Z"));
        assertThat(e.payload().get("reclamationId").asInt()).isEqualTo(7);
    }

    @Test
    @DisplayName("JSON invalide : message ignoré sans exception (le consommateur ne boucle pas)")
    void jsonInvalide() {
        assertThatCode(() -> consumer.onMessage("ceci n'est pas du json {")).doesNotThrowAnyException();

        verifyNoInteractions(processor);
    }
}
