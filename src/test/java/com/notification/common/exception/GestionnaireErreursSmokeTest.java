package com.notification.common.exception;

import com.notification.notification.dto.PreferencesDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Chaque méthode du gestionnaire d'erreurs, appelée directement (statut, type, code, instance). */
@DisplayName("SMOKE GestionnaireErreurs (ProblemDetail)")
class GestionnaireErreursSmokeTest {

    private final GestionnaireErreurs gestionnaire = new GestionnaireErreurs();
    private final MockHttpServletRequest requete = new MockHttpServletRequest("PATCH", "/api/notifications/9/lue");

    @SuppressWarnings("unused")
    private void cible(PreferencesDto corps) {
        // méthode factice : sert uniquement à fabriquer un MethodParameter
    }

    private void verifier(ProblemDetail p, int statut, String typeCourt, String titre, String code) {
        assertThat(p.getStatus()).isEqualTo(statut);
        assertThat(p.getType().toString()).isEqualTo("https://gestion.eniad/erreurs/" + typeCourt);
        assertThat(p.getTitle()).isEqualTo(titre);
        assertThat(p.getInstance().toString()).isEqualTo("/api/notifications/9/lue");
        assertThat(p.getProperties()).containsEntry("code", code);
    }

    @Test
    @DisplayName("NotificationIntrouvableException -> 404 NOTIFICATION_INTROUVABLE")
    void introuvable() {
        ProblemDetail p = gestionnaire.introuvable(new NotificationIntrouvableException(9L), requete);

        verifier(p, 404, "notification-introuvable", "Notification introuvable", "NOTIFICATION_INTROUVABLE");
        assertThat(p.getDetail()).isEqualTo("Aucune notification avec l'identifiant 9.");
    }

    @Test
    @DisplayName("AccesRefuseException -> 403 ACCES_REFUSE")
    void accesRefuse() {
        ProblemDetail p = gestionnaire.accesRefuse(new AccesRefuseException("Pas à vous."), requete);

        verifier(p, 403, "acces-refuse", "Accès refusé", "ACCES_REFUSE");
        assertThat(p.getDetail()).isEqualTo("Pas à vous.");
    }

    @Test
    @DisplayName("NonAuthentifieException -> 401 NON_AUTHENTIFIE")
    void nonAuthentifie() {
        ProblemDetail p = gestionnaire.nonAuthentifie(new NonAuthentifieException(), requete);

        verifier(p, 401, "non-authentifie", "Non authentifié", "NON_AUTHENTIFIE");
        assertThat(p.getDetail()).isEqualTo("Authentification requise.");
    }

    @Test
    @DisplayName("MethodArgumentNotValidException (champ en erreur) -> 400 avec le nom du champ")
    void champInvalide() throws Exception {
        Method m = GestionnaireErreursSmokeTest.class.getDeclaredMethod("cible", PreferencesDto.class);
        BeanPropertyBindingResult resultat = new BeanPropertyBindingResult(new Object(), "preferencesDto");
        resultat.addError(new FieldError("preferencesDto", "emailActif", "obligatoire"));

        ProblemDetail p = gestionnaire.champInvalide(
                new MethodArgumentNotValidException(new MethodParameter(m, 0), resultat), requete);

        verifier(p, 400, "requete-invalide", "Requête invalide", "REQUETE_INVALIDE");
        assertThat(p.getDetail()).isEqualTo("Le champ emailActif est obligatoire.");
    }

    @Test
    @DisplayName("MethodArgumentNotValidException (sans champ précis) -> 400 message générique")
    void champInvalide_sansChamp() throws Exception {
        Method m = GestionnaireErreursSmokeTest.class.getDeclaredMethod("cible", PreferencesDto.class);
        BeanPropertyBindingResult resultat = new BeanPropertyBindingResult(new Object(), "preferencesDto");

        ProblemDetail p = gestionnaire.champInvalide(
                new MethodArgumentNotValidException(new MethodParameter(m, 0), resultat), requete);

        assertThat(p.getStatus()).isEqualTo(400);
        assertThat(p.getDetail()).isEqualTo("La requête contient des données invalides.");
    }

    @Test
    @DisplayName("HttpMessageNotReadableException -> 400 corps absent ou mal formé")
    void corpsIllisible() {
        ProblemDetail p = gestionnaire.corpsIllisible(mock(HttpMessageNotReadableException.class), requete);

        verifier(p, 400, "requete-invalide", "Requête invalide", "REQUETE_INVALIDE");
        assertThat(p.getDetail()).isEqualTo("Le corps de la requête est absent ou mal formé.");
    }

    @Test
    @DisplayName("MethodArgumentTypeMismatchException -> 400 avec le nom du paramètre")
    void mauvaisType() {
        MethodArgumentTypeMismatchException e = mock(MethodArgumentTypeMismatchException.class);
        when(e.getName()).thenReturn("id");

        ProblemDetail p = gestionnaire.mauvaisType(e, requete);

        verifier(p, 400, "requete-invalide", "Requête invalide", "REQUETE_INVALIDE");
        assertThat(p.getDetail()).isEqualTo("Le paramètre id a une valeur invalide.");
    }
}
