package com.notification.messaging.handler;

import com.notification.messaging.event.EventEnvelope;

public interface EventHandler {
    String eventType();            // ex. "ReclamationDeposee"
    void handle(EventEnvelope event);
}