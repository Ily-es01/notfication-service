package com.notification.messaging.handler;

import com.notification.messaging.event.EventEnvelope;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Enregistre un {@link EventHandler} pour chacun des 9 événements métier de la fiche (section 3),
 * afin que {@link com.notification.messaging.consumer.IdempotentEventProcessor} puisse les router.
 */
@Configuration
public class NotificationEventHandlersConfig {

    @Bean
    EventHandler decisionAdmissionHandler(NotificationEventDispatcher d) {
        return handler("DecisionAdmission", d);
    }

    @Bean
    EventHandler filiereAffecteeHandler(NotificationEventDispatcher d) {
        return handler("FiliereAffectee", d);
    }

    @Bean
    EventHandler resultatsPubliesHandler(NotificationEventDispatcher d) {
        return handler("ResultatsPublies", d);
    }

    @Bean
    EventHandler reclamationDeposeeHandler(NotificationEventDispatcher d) {
        return handler("ReclamationDeposee", d);
    }

    @Bean
    EventHandler reclamationAccepteeHandler(NotificationEventDispatcher d) {
        return handler("ReclamationAcceptee", d);
    }

    @Bean
    EventHandler reclamationRejeteeHandler(NotificationEventDispatcher d) {
        return handler("ReclamationRejetee", d);
    }

    @Bean
    EventHandler noteModifieeHandler(NotificationEventDispatcher d) {
        return handler("NoteModifiee", d);
    }

    @Bean
    EventHandler redoublantsArretesHandler(NotificationEventDispatcher d) {
        return handler("RedoublantsArretes", d);
    }

    @Bean
    EventHandler alerteEchecS9Handler(NotificationEventDispatcher d) {
        return handler("AlerteEchecS9", d);
    }

    private static EventHandler handler(String eventType, NotificationEventDispatcher dispatcher) {
        return new EventHandler() {
            @Override
            public String eventType() {
                return eventType;
            }

            @Override
            public void handle(EventEnvelope event) {
                dispatcher.dispatcher(event);
            }
        };
    }
}
