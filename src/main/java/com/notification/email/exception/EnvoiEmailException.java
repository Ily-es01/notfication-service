package com.notification.email.exception;

/** L'e-mail n'a pas pu être remis au serveur SMTP (serveur arrêté, délai dépassé...). */
public class EnvoiEmailException extends RuntimeException {

    public EnvoiEmailException(String destinataire, Throwable cause) {
        super("Échec d'envoi de l'e-mail à " + destinataire, cause);
    }
}