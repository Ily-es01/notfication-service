package com.notification.common.exception;

/** La notification demandée n'existe pas (404). */
public class NotificationIntrouvableException extends RuntimeException {

    public NotificationIntrouvableException(Long id) {
        super("Aucune notification avec l'identifiant " + id + ".");
    }
}