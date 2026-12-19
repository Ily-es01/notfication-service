package com.notification.messaging.event;

/**
 * Qui doit recevoir la notification (section 3 de la fiche).
 * L'événement ne contient pas toujours l'adresse ni l'identifiant : ils sont lus par Feign.
 */
public enum DestinataireCible {

    /** Candidat à l'admission : e-mail lu dans le dossier (pas de compte dans l'application). */
    CANDIDAT,

    /** Un étudiant : identifiant et e-mail lus dans inscription-service. */
    ETUDIANT,

    /** Tous les étudiants du PV publié : une notification par étudiant. */
    ETUDIANTS_DU_PV,

    /** Enseignant responsable de l'élément concerné : lu dans referentiel-service. */
    ENSEIGNANT_RESPONSABLE,

    /** Chaque étudiant de la liste de redoublants : une notification par étudiant. */
    ETUDIANTS_DE_LA_LISTE,

    /** Coordonnateur de la filière : lu dans referentiel-service. */
    COORDONNATEUR_FILIERE
}