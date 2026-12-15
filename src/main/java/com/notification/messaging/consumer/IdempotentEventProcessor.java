package com.notification.messaging.consumer;

import com.notification.messaging.event.EventEnvelope;
import com.notification.messaging.handler.EventHandler;
import com.notification.notification.entity.EvenementTraite;
import com.notification.notification.repository.EvenementTraiteRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class IdempotentEventProcessor {

    private final EvenementTraiteRepository repo;
    private final TransactionTemplate tx;
    private final Map<String, EventHandler> handlers;

    public IdempotentEventProcessor(EvenementTraiteRepository repo,
                                    TransactionTemplate tx,
                                    List<EventHandler> list) {
        this.repo = repo;
        this.tx = tx;
        this.handlers = list.stream()
                .collect(Collectors.toMap(EventHandler::eventType, Function.identity()));
    }

    public void process(EventEnvelope e) {
        if (e == null || e.eventId() == null || e.eventId().isBlank()) {
            log.warn("Événement ignoré : eventId manquant");
            return;
        }
        if (repo.existsByEventId(e.eventId())) {
            log.info("Déjà traité : {}", e.eventId());
            return;
        }
        EventHandler h = handlers.get(e.eventType());
        if (h == null) {
            log.warn("Événement inconnu : {}", e.eventType());
            return;
        }
        try {
            tx.executeWithoutResult(_ -> {
                repo.saveAndFlush(new EvenementTraite(e.eventId()));
                h.handle(e);
            });
        } catch (DataIntegrityViolationException dup) {
            log.info("Doublon concurrent ignoré : {}", e.eventId());
        }
    }
}