package com.notification.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Personne retrouvée dans l'annuaire : identifiant Keycloak (« sub »), e-mail et nom. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ContactDto(String keycloakId, String email, String nom, String prenom) {
}