package com.notification.messaging.event;

import com.notification.notification.enums.Canal;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Correspondance « événement métier → message » (section 3 de la fiche).
 * Chaque constante donne : le destinataire, les canaux, le titre, le message et le lien.
 * Le nom de la constante est enregistré dans la colonne « type » de la notification.
 * Aucune note ne figure dans ces textes : l'utilisateur est renvoyé vers l'application.
 */
public enum MessageNotification {

    DECISION_ADMISSION("DecisionAdmission", null,
            DestinataireCible.CANDIDAT, Set.of(Canal.EMAIL),
            "Décision sur votre dossier d'admission",
            "Une décision a été prise sur votre dossier d'admission. Connectez-vous à l'application pour la consulter.",
            "/admission/mon-dossier"),

    FILIERE_AFFECTEE("FiliereAffectee", null,
            DestinataireCible.ETUDIANT, Set.of(Canal.EMAIL, Canal.IN_APP),
            "Votre filière pour l'année à venir",
            "Votre filière pour l'année à venir est disponible. Consultez-la dans l'application.",
            "/inscription/ma-filiere"),

    RESULTATS_PUBLIES_PROVISOIRES("ResultatsPublies", "PROVISOIRE",
            DestinataireCible.ETUDIANTS_DU_PV, Set.of(Canal.IN_APP, Canal.EMAIL),
            "Vos notes sont disponibles",
            "Vos notes sont disponibles. Vous pouvez déposer une réclamation jusqu'au {dateLimite}.",
            "/notes"),

    RESULTATS_PUBLIES_DEFINITIFS("ResultatsPublies", "DEFINITIF",
            DestinataireCible.ETUDIANTS_DU_PV, Set.of(Canal.IN_APP),
            "Les résultats définitifs sont publiés",
            "Les résultats définitifs sont publiés. Consultez-les dans l'application.",
            "/notes"),

    RECLAMATION_DEPOSEE("ReclamationDeposee", null,
            DestinataireCible.ENSEIGNANT_RESPONSABLE, Set.of(Canal.EMAIL, Canal.IN_APP),
            "Nouvelle réclamation sur un de vos éléments",
            "Un étudiant a déposé une réclamation sur l'un de vos éléments. Traitez-la dans l'application.",
            "/reclamations/a-traiter"),

    RECLAMATION_ACCEPTEE("ReclamationAcceptee", null,
            DestinataireCible.ETUDIANT, Set.of(Canal.EMAIL, Canal.IN_APP),
            "Réclamation acceptée, nouvelle note",
            "Votre réclamation a été acceptée et votre note a été mise à jour. Consultez-la dans l'application.",
            "/reclamations/mes-reclamations"),

    RECLAMATION_REJETEE("ReclamationRejetee", null,
            DestinataireCible.ETUDIANT, Set.of(Canal.EMAIL, Canal.IN_APP),
            "Réclamation rejetée, réponse de l'enseignant",
            "Votre réclamation a été rejetée. Consultez la réponse de l'enseignant dans l'application.",
            "/reclamations/mes-reclamations"),

    NOTE_MODIFIEE("NoteModifiee", null,
            DestinataireCible.ETUDIANT, Set.of(Canal.IN_APP),
            "Une de vos notes a été modifiée",
            "Une de vos notes a été modifiée. Consultez-la dans l'application.",
            "/notes"),

    REDOUBLANTS_ARRETES("RedoublantsArretes", null,
            DestinataireCible.ETUDIANTS_DE_LA_LISTE, Set.of(Canal.EMAIL, Canal.IN_APP),
            "Votre année n'est pas validée : modules à repasser",
            "Votre année n'est pas validée. Consultez la liste des modules à repasser dans l'application.",
            "/notes/modules-a-repasser"),

    ALERTE_ECHEC_S9("AlerteEchecS9", null,
            DestinataireCible.COORDONNATEUR_FILIERE, Set.of(Canal.EMAIL, Canal.IN_APP),
            "Étudiants de 5e année en échec au S9",
            "Des étudiants de 5e année sont en échec au S9. Consultez la liste dans l'application.",
            "/filieres/alerte-echec-s9");

    private final String evenement;
    private final String variante;
    private final DestinataireCible destinataire;
    private final Set<Canal> canaux;
    private final String titre;
    private final String modeleMessage;
    private final String lien;

    MessageNotification(String evenement, String variante, DestinataireCible destinataire,
                        Set<Canal> canaux, String titre, String modeleMessage, String lien) {
        this.evenement = evenement;
        this.variante = variante;
        this.destinataire = destinataire;
        this.canaux = canaux;
        this.titre = titre;
        this.modeleMessage = modeleMessage;
        this.lien = lien;
    }

    /** Nom de l'événement Kafka, tel que retourné par EventHandler.eventType(). */
    public String evenement() { return evenement; }

    /** PROVISOIRE ou DEFINITIF pour ResultatsPublies ; null pour les autres événements. */
    public String variante() { return variante; }

    public DestinataireCible destinataire() { return destinataire; }

    public Set<Canal> canaux() { return canaux; }

    public String titre() { return titre; }

    /** Texte du message, avec d'éventuels paramètres entre accolades, ex. {dateLimite}. */
    public String modeleMessage() { return modeleMessage; }

    /** Lien relatif vers la page de l'application. */
    public String lien() { return lien; }

    /** Valeur à enregistrer dans Notification.type. */
    public String type() { return name(); }

    public boolean parEmail() { return canaux.contains(Canal.EMAIL); }

    public boolean dansApplication() { return canaux.contains(Canal.IN_APP); }

    /** Remplace chaque {cle} du modèle par sa valeur. */
    public String message(Map<String, String> valeurs) {
        String resultat = modeleMessage;
        for (Map.Entry<String, String> e : valeurs.entrySet()) {
            resultat = resultat.replace("{" + e.getKey() + "}", e.getValue());
        }
        return resultat;
    }

    /**
     * Retrouve le message d'un événement. Si l'événement n'a qu'un seul message, la variante est
     * ignorée ; pour ResultatsPublies, elle doit valoir PROVISOIRE ou DEFINITIF.
     */
    public static Optional<MessageNotification> trouver(String evenement, String variante) {
        List<MessageNotification> candidats = Arrays.stream(values())
                .filter(m -> m.evenement.equals(evenement))
                .toList();
        if (candidats.size() == 1) {
            return Optional.of(candidats.get(0));
        }
        return candidats.stream()
                .filter(m -> m.variante != null && m.variante.equalsIgnoreCase(variante))
                .findFirst();
    }

    public static Optional<MessageNotification> trouver(String evenement) {
        return trouver(evenement, null);
    }
}