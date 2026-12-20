package com.notification.messaging.consumer;

import com.notification.messaging.event.EventEnvelope;
import com.notification.messaging.handler.EventHandler;
import com.notification.notification.entity.EvenementTraite;
import com.notification.notification.repository.EvenementTraiteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Idempotence Kafka : un même eventId ne doit produire qu'un seul traitement. */
@DisplayName("SMOKE IdempotentEventProcessor")
class IdempotentEventProcessorSmokeTest {

    private EvenementTraiteRepository repo;
    private PlatformTransactionManager gestionnaireTx;
    private EventHandler handler;
    private IdempotentEventProcessor processor;

    private static EventEnvelope evenement(String id, String type) {
        return new EventEnvelope(id, type, Instant.parse("2026-06-26T16:40:00Z"), null);
    }

    @BeforeEach
    void preparer() {
        repo = mock(EvenementTraiteRepository.class);
        gestionnaireTx = mock(PlatformTransactionManager.class);
        when(gestionnaireTx.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        handler = mock(EventHandler.class);
        when(handler.eventType()).thenReturn("ReclamationDeposee");
        processor = new IdempotentEventProcessor(repo, new TransactionTemplate(gestionnaireTx), List.of(handler));
    }

    @Test
    @DisplayName("événement nouveau : enregistré comme traité PUIS passé au handler, transaction validée")
    void nominal() {
        EventEnvelope e = evenement("evt-1", "ReclamationDeposee");

        processor.process(e);

        ArgumentCaptor<EvenementTraite> capteur = ArgumentCaptor.forClass(EvenementTraite.class);
        verify(repo).saveAndFlush(capteur.capture());
        assertThat(capteur.getValue().getEventId()).isEqualTo("evt-1");
        verify(handler).handle(e);
        verify(gestionnaireTx).commit(any());
    }

    @Test
    @DisplayName("événement déjà traité : ignoré, handler non appelé")
    void dejaTraite() {
        when(repo.existsByEventId("evt-2")).thenReturn(true);

        processor.process(evenement("evt-2", "ReclamationDeposee"));

        verify(handler, never()).handle(any());
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("événement null, eventId null ou vide : ignoré sans erreur")
    void eventIdManquant() {
        assertThatCode(() -> {
            processor.process(null);
            processor.process(evenement(null, "ReclamationDeposee"));
            processor.process(evenement("   ", "ReclamationDeposee"));
        }).doesNotThrowAnyException();

        verify(handler, never()).handle(any());
        verifyNoInteractions(repo);
    }

    @Test
    @DisplayName("type d'événement inconnu : ignoré, rien d'enregistré")
    void typeInconnu() {
        processor.process(evenement("evt-3", "TypeQuiNExistePas"));

        verify(handler, never()).handle(any());
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("doublon concurrent (contrainte d'unicité) : absorbé, handler non appelé")
    void doublonConcurrent() {
        when(repo.saveAndFlush(any(EvenementTraite.class))).thenThrow(new DataIntegrityViolationException("dup"));

        assertThatCode(() -> processor.process(evenement("evt-4", "ReclamationDeposee")))
                .doesNotThrowAnyException();

        verify(handler, never()).handle(any());
    }

    @Test
    @DisplayName("le handler échoue : l'exception remonte et la transaction est annulée (rollback)")
    void handlerEnEchec() {
        EventEnvelope e = evenement("evt-5", "ReclamationDeposee");
        doThrow(new IllegalStateException("boom")).when(handler).handle(e);

        assertThatThrownBy(() -> processor.process(e)).isInstanceOf(IllegalStateException.class);

        verify(gestionnaireTx).rollback(any());
        verify(gestionnaireTx, never()).commit(any());
    }

    @Test
    @DisplayName("deux handlers pour le même type d'événement : refusé dès la construction")
    void handlersEnDouble() {
        EventHandler autre = mock(EventHandler.class);
        when(autre.eventType()).thenReturn("ReclamationDeposee");

        assertThatThrownBy(() -> new IdempotentEventProcessor(repo, new TransactionTemplate(gestionnaireTx),
                List.of(handler, autre))).isInstanceOf(IllegalStateException.class);
    }
}
