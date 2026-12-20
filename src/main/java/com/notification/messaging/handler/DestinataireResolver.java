package com.notification.messaging.handler;

import com.notification.client.AnnuaireService;
import com.notification.client.ContactDto;
import com.notification.messaging.event.DestinataireCible;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Résout le ou les destinataires d'un événement métier à partir du payload JSON
 * et des clients Feign ({@link AnnuaireService}) lorsque l'identifiant Keycloak
 * ou l'e-mail ne figure pas directement dans l'événement.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DestinataireResolver {

    private final AnnuaireService annuaireService;

    public List<Destinataire> resoudre(DestinataireCible cible, JsonNode payload) {
        if (payload == null) {
            return List.of();
        }
        return switch (cible) {
            case CANDIDAT -> resoudreCandidat(payload);
            case ETUDIANT -> resoudreUnEtudiant(payload);
            case ETUDIANTS_DU_PV, ETUDIANTS_DE_LA_LISTE -> resoudreListeEtudiants(payload);
            case ENSEIGNANT_RESPONSABLE -> resoudreEnseignant(payload);
            case COORDONNATEUR_FILIERE -> resoudreCoordonnateur(payload);
        };
    }

    private List<Destinataire> resoudreCandidat(JsonNode payload) {
        String email = texte(payload, "email");
        if (email == null) {
            log.warn("Candidat sans adresse e-mail dans le payload DecisionAdmission");
            return List.of();
        }
        String id = Optional.ofNullable(texte(payload, "candidatId"))
                .orElseGet(() -> Optional.ofNullable(texte(payload, "dossierId")).orElse("candidat"));
        return List.of(new Destinataire(tronquerId(id), email, true));
    }

    private List<Destinataire> resoudreUnEtudiant(JsonNode payload) {
        String etudiantId = texte(payload, "etudiantId");
        if (etudiantId == null) {
            log.warn("Champ etudiantId absent du payload");
            return List.of();
        }
        return annuaireService.etudiant(etudiantId)
                .map(DestinataireResolver::versDestinataire)
                .map(List::of)
                .orElseGet(() -> {
                    log.warn("Étudiant introuvable dans l'annuaire : {}", etudiantId);
                    return List.of();
                });
    }

    private List<Destinataire> resoudreListeEtudiants(JsonNode payload) {
        JsonNode node = payload.get("etudiantIds");
        if (node == null || !node.isArray() || node.isEmpty()) {
            log.warn("Champ etudiantIds absent ou vide dans le payload");
            return List.of();
        }
        List<String> ids = new ArrayList<>();
        for (JsonNode item : node) {
            if (item != null && !item.isNull() && !item.asString().isBlank()) {
                ids.add(item.asString().trim());
            }
        }
        if (ids.isEmpty()) {
            return List.of();
        }
        return annuaireService.etudiants(ids).stream()
                .map(DestinataireResolver::versDestinataire)
                .toList();
    }

    private List<Destinataire> resoudreEnseignant(JsonNode payload) {
        String elementId = texte(payload, "elementId");
        Optional<ContactDto> contact = Optional.empty();
        if (elementId != null) {
            contact = annuaireService.enseignantResponsable(elementId);
        } else {
            String enseignantId = texte(payload, "enseignantId");
            if (enseignantId != null) {
                contact = annuaireService.enseignant(enseignantId);
            }
        }
        return contact.map(DestinataireResolver::versDestinataire)
                .map(List::of)
                .orElseGet(() -> {
                    log.warn("Enseignant responsable introuvable pour le payload fourni");
                    return List.of();
                });
    }

    private List<Destinataire> resoudreCoordonnateur(JsonNode payload) {
        String filiereId = texte(payload, "filiereId");
        if (filiereId == null) {
            log.warn("Champ filiereId absent du payload AlerteEchecS9");
            return List.of();
        }
        return annuaireService.coordonnateur(filiereId)
                .map(DestinataireResolver::versDestinataire)
                .map(List::of)
                .orElseGet(() -> {
                    log.warn("Coordonnateur introuvable pour la filière : {}", filiereId);
                    return List.of();
                });
    }

    private static Destinataire versDestinataire(ContactDto contact) {
        return new Destinataire(tronquerId(contact.keycloakId()), contact.email(), false);
    }

    private static String tronquerId(String id) {
        if (id == null || id.isBlank()) {
            return "inconnu";
        }
        return id.length() <= 64 ? id : id.substring(0, 64);
    }

    static String texte(JsonNode payload, String champ) {
        JsonNode node = payload.get(champ);
        if (node == null || node.isNull()) {
            return null;
        }
        String valeur = node.asString();
        return (valeur == null || valeur.isBlank()) ? null : valeur.trim();
    }

    /** Représente un destinataire prêt à recevoir une notification. */
    public record Destinataire(String destinataireId, String email, boolean sansCompte) {}
}
