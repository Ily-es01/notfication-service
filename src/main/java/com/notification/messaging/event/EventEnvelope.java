package com.notification.messaging.event;

import tools.jackson.databind.JsonNode;

import java.time.Instant;

public record EventEnvelope(String eventId, String eventType, Instant occurredAt, JsonNode payload) {}
