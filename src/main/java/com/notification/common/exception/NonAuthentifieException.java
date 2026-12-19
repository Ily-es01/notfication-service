package com.notification.common.exception;

/** Aucun utilisateur identifié dans la requête (401). */
public class NonAuthentifieException extends RuntimeException {

    public NonAuthentifieException() {
        super("Authentification requise.");
    }
}