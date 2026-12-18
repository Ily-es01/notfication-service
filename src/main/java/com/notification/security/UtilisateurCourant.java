package com.notification.security;

public interface UtilisateurCourant {
    /** Identifiant Keycloak de l'utilisateur connecté (claim "sub" du JWT). */
    String id();

    /** true si le jeton contient ce rôle realm (ex. "SCOLARITE"). */
    boolean aLeRole(String role);
}
