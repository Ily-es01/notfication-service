package com.notification.client;

import feign.FeignException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Point d'entrée des handlers pour retrouver les identifiants et e-mails manquants dans les événements.
 * - introuvable (404) → Optional vide : au handler de décider (ignorer, journaliser...) ;
 * - service en panne → AnnuaireIndisponibleException, après nouvelles tentatives.
 */
@Service
public class AnnuaireService {

    /** Évite des URL trop longues quand on demande beaucoup d'étudiants d'un coup. */
    private static final int TAILLE_LOT = 50;

    private final InscriptionClient inscription;
    private final ReferentielClient referentiel;
    private final AppelResilient appel;

    public AnnuaireService(InscriptionClient inscription, ReferentielClient referentiel, AppelResilient appel) {
        this.inscription = inscription;
        this.referentiel = referentiel;
        this.appel = appel;
    }

    public Optional<ContactDto> etudiant(String etudiantId) {
        return appel.surInscription(() -> uniqueOuVide(() -> inscription.etudiant(etudiantId)));
    }

    /** Les étudiants trouvés : la liste peut être plus courte que celle demandée. */
    public List<ContactDto> etudiants(Collection<String> etudiantIds) {
        List<String> ids = List.copyOf(new LinkedHashSet<>(etudiantIds));
        List<ContactDto> resultat = new ArrayList<>();
        for (int debut = 0; debut < ids.size(); debut += TAILLE_LOT) {
            List<String> lot = ids.subList(debut, Math.min(debut + TAILLE_LOT, ids.size()));
            resultat.addAll(appel.surInscription(() -> inscription.etudiants(lot)));
        }
        return resultat;
    }

    public Optional<ContactDto> enseignant(String enseignantId) {
        return appel.surReferentiel(() -> uniqueOuVide(() -> referentiel.enseignant(enseignantId)));
    }

    public Optional<ContactDto> enseignantResponsable(String elementId) {
        return appel.surReferentiel(() -> uniqueOuVide(() -> referentiel.enseignantResponsable(elementId)));
    }

    public Optional<ContactDto> coordonnateur(String filiereId) {
        return appel.surReferentiel(() -> uniqueOuVide(() -> referentiel.coordonnateur(filiereId)));
    }

    /** Un 404 n'est pas une panne : il ne doit déclencher ni nouvelle tentative ni disjoncteur. */
    private static <T> Optional<T> uniqueOuVide(Supplier<T> requete) {
        try {
            return Optional.ofNullable(requete.get());
        } catch (FeignException.NotFound e) {
            return Optional.empty();
        }
    }
}