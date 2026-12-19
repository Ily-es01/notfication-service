package com.notification.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * inscription-service : les étudiants.
 * URL vide → découverte par Eureka (nom « inscription-service »).
 * URL renseignée (profil local) → appel direct, par exemple vers WireMock.
 */
@FeignClient(name = "inscription-service", url = "${clients.inscription.url:}")
public interface InscriptionClient {

    @GetMapping("/api/etudiants/{id}")
    ContactDto etudiant(@PathVariable("id") String id);

    /** Plusieurs étudiants en une requête : ?ids=1&ids=2... */
    @GetMapping("/api/etudiants")
    List<ContactDto> etudiants(@RequestParam("ids") List<String> ids);
}