package com.notification.messaging.consumer;

import com.notification.messaging.event.EventEnvelope;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventConsumer {

    private final ObjectMapper mapper;
    private final IdempotentEventProcessor processor;

    @KafkaListener(topics = "#{'${notification.topics}'.split(',')}")
    public void onMessage(String json) {
        try {
            EventEnvelope event = mapper.readValue(json, EventEnvelope.class);
            processor.process(event);
        } catch (JacksonException ex) {
            log.error("Message Kafka JSON invalide ignoré : {}", json, ex);
        }
    }
}