package com.notification.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** referentiel-service : les enseignants et les coordonnateurs de filière. */
@FeignClient(name = "referentiel-service", url = "${clients.referentiel.url:}")
public interface ReferentielClient {

    @GetMapping("/api/enseignants/{id}")
    ContactDto enseignant(@PathVariable("id") String id);

    @GetMapping("/api/elements/{elementId}/enseignant-responsable")
    ContactDto enseignantResponsable(@PathVariable("elementId") String elementId);

    @GetMapping("/api/filieres/{filiereId}/coordonnateur")
    ContactDto coordonnateur(@PathVariable("filiereId") String filiereId);
}