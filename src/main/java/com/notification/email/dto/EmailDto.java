package com.notification.email.dto;

/** Un e-mail prêt à partir : version HTML et version texte brut de secours. */
public record EmailDto(String destinataire, String sujet, String html, String texte) {
}