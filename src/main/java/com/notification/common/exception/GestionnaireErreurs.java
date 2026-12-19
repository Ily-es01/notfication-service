package com.notification.common.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Transforme les exceptions en réponses ProblemDetail (RFC 7807), comme le demandent les conventions. */
@RestControllerAdvice
public class GestionnaireErreurs {

    private static final String BASE_TYPE = "https://gestion.eniad/erreurs/";

    /** 404 : notification inexistante. */
    @ExceptionHandler(NotificationIntrouvableException.class)
    public ProblemDetail introuvable(NotificationIntrouvableException e, HttpServletRequest requete) {
        return probleme(HttpStatus.NOT_FOUND, "notification-introuvable", "Notification introuvable",
                e.getMessage(), "NOTIFICATION_INTROUVABLE", requete);
    }

    /** 403 : notification d'un autre utilisateur, ou rôle insuffisant. */
    @ExceptionHandler(AccesRefuseException.class)
    public ProblemDetail accesRefuse(AccesRefuseException e, HttpServletRequest requete) {
        return probleme(HttpStatus.FORBIDDEN, "acces-refuse", "Accès refusé",
                e.getMessage(), "ACCES_REFUSE", requete);
    }

    /** 401 : personne n'est identifié dans la requête. */
    @ExceptionHandler(NonAuthentifieException.class)
    public ProblemDetail nonAuthentifie(NonAuthentifieException e, HttpServletRequest requete) {
        return probleme(HttpStatus.UNAUTHORIZED, "non-authentifie", "Non authentifié",
                e.getMessage(), "NON_AUTHENTIFIE", requete);
    }

    /** 400 : un champ du corps ne respecte pas sa contrainte (@NotNull...). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail champInvalide(MethodArgumentNotValidException e, HttpServletRequest requete) {
        FieldError champ = e.getBindingResult().getFieldError();
        String detail = champ == null
                ? "La requête contient des données invalides."
                : "Le champ " + champ.getField() + " est obligatoire.";
        return requeteInvalide(detail, requete);
    }

    /** 400 : corps absent ou JSON mal formé. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail corpsIllisible(HttpMessageNotReadableException e, HttpServletRequest requete) {
        return requeteInvalide("Le corps de la requête est absent ou mal formé.", requete);
    }

    /** 400 : paramètre du mauvais type, par exemple /api/notifications/abc/lue. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail mauvaisType(MethodArgumentTypeMismatchException e, HttpServletRequest requete) {
        return requeteInvalide("Le paramètre " + e.getName() + " a une valeur invalide.", requete);
    }

    private ProblemDetail requeteInvalide(String detail, HttpServletRequest requete) {
        return probleme(HttpStatus.BAD_REQUEST, "requete-invalide", "Requête invalide",
                detail, "REQUETE_INVALIDE", requete);
    }

    private ProblemDetail probleme(HttpStatus statut, String typeCourt, String titre,
                                   String detail, String code, HttpServletRequest requete) {
        ProblemDetail probleme = ProblemDetail.forStatusAndDetail(statut, detail);
        probleme.setType(URI.create(BASE_TYPE + typeCourt));
        probleme.setTitle(titre);
        probleme.setInstance(URI.create(requete.getRequestURI()));
        probleme.setProperty("code", code);
        return probleme;
    }
}