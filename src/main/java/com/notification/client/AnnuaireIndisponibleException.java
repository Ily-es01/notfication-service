package com.notification.client;

/**
 * Levée quand l'annuaire (inscription ou référentiel) ne répond pas, après les nouvelles tentatives
 * ou parce que le disjoncteur est ouvert. L'événement en cours n'est alors pas marqué « traité ».
 */
public class AnnuaireIndisponibleException extends RuntimeException {

    public AnnuaireIndisponibleException(String service, Throwable cause) {
        super("Service indisponible : " + service, cause);
    }
}
