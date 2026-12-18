package com.notification.common.exception;

/** L'utilisateur est connecté mais n'a pas le droit (403). */
public class AccesRefuseException extends RuntimeException {

    public AccesRefuseException(String message) {
        super(message);
    }
}