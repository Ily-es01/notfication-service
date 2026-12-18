package com.notification.notification.dto;

/** Réponse de GET /moi/compteur : {"nonLues": 3}. */
public record CompteurDto(long nonLues) {
}