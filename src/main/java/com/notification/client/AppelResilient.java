package com.notification.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

/**
 * Entoure un appel Feign de nouvelles tentatives (Retry) et d'un disjoncteur (CircuitBreaker).
 * Un disjoncteur par service, réglé dans application.properties (resilience4j.*.instances.*).
 * Le Retry est à l'extérieur : il ne rejoue pas quand le disjoncteur est ouvert.
 * Les annotations ne fonctionnent que sur un appel venant d'un autre bean : c'est pourquoi
 * cette classe est séparée de AnnuaireService.
 */
@Component
public class AppelResilient {

    @Retry(name = "inscription", fallbackMethod = "inscriptionIndisponible")
    @CircuitBreaker(name = "inscription")
    public <T> T surInscription(Supplier<T> appel) {
        return appel.get();
    }

    @Retry(name = "referentiel", fallbackMethod = "referentielIndisponible")
    @CircuitBreaker(name = "referentiel")
    public <T> T surReferentiel(Supplier<T> appel) {
        return appel.get();
    }

    private <T> T inscriptionIndisponible(Supplier<T> appel, Throwable cause) {
        throw new AnnuaireIndisponibleException("inscription-service", cause);
    }

    private <T> T referentielIndisponible(Supplier<T> appel, Throwable cause) {
        throw new AnnuaireIndisponibleException("referentiel-service", cause);
    }
}