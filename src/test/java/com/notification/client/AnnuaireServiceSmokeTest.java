package com.notification.client;

import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * AnnuaireService avec les clients Feign simulés. AppelResilient est instancié tel quel :
 * hors contexte Spring ses annotations @Retry/@CircuitBreaker sont inactives, l'appel passe directement.
 */
@DisplayName("SMOKE AnnuaireService (clients Feign simulés)")
class AnnuaireServiceSmokeTest {

    private InscriptionClient inscription;
    private ReferentielClient referentiel;
    private AnnuaireService service;

    private static ContactDto contact(String id) {
        return new ContactDto(id, id + "@exemple.ma", "Nom " + id, "Prenom " + id);
    }

    @BeforeEach
    void preparer() {
        inscription = mock(InscriptionClient.class);
        referentiel = mock(ReferentielClient.class);
        service = new AnnuaireService(inscription, referentiel, new AppelResilient());
    }

    @Test
    @DisplayName("etudiant : trouvé -> Optional rempli")
    void etudiant_trouve() {
        when(inscription.etudiant("e1")).thenReturn(contact("e1"));

        assertThat(service.etudiant("e1")).contains(contact("e1"));
    }

    @Test
    @DisplayName("etudiant : 404 -> Optional vide (ce n'est pas une panne)")
    void etudiant_404() {
        when(inscription.etudiant("zzz")).thenThrow(mock(FeignException.NotFound.class));

        assertThat(service.etudiant("zzz")).isEmpty();
    }

    @Test
    @DisplayName("etudiant : réponse vide (null) -> Optional vide")
    void etudiant_null() {
        when(inscription.etudiant("e2")).thenReturn(null);

        assertThat(service.etudiant("e2")).isEmpty();
    }

    @Test
    @DisplayName("etudiant : erreur 500 -> l'exception remonte (pas avalée comme un 404)")
    void etudiant_500() {
        when(inscription.etudiant("e3")).thenThrow(mock(FeignException.InternalServerError.class));

        assertThatThrownBy(() -> service.etudiant("e3")).isInstanceOf(FeignException.class);
    }

    @Test
    @DisplayName("etudiants : doublons retirés et requêtes par lots de 50 (110 ids -> 50 + 50 + 10)")
    @SuppressWarnings("unchecked")
    void etudiants_lots() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 110; i++) {
            ids.add("e" + i);
        }
        for (int i = 0; i < 10; i++) {
            ids.add("e" + i); // 10 doublons
        }
        when(inscription.etudiants(anyList())).thenAnswer(inv ->
                ((List<String>) inv.getArgument(0)).stream().map(AnnuaireServiceSmokeTest::contact).toList());

        List<ContactDto> resultat = service.etudiants(ids);

        ArgumentCaptor<List<String>> lots = ArgumentCaptor.forClass(List.class);
        verify(inscription, times(3)).etudiants(lots.capture());
        assertThat(lots.getAllValues()).extracting(List::size).containsExactly(50, 50, 10);
        assertThat(resultat).hasSize(110);
        assertThat(resultat.get(0).keycloakId()).isEqualTo("e0");
        assertThat(resultat).extracting(ContactDto::keycloakId).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("etudiants : liste vide -> aucun appel au service distant")
    void etudiants_vide() {
        assertThat(service.etudiants(List.of())).isEmpty();

        verifyNoInteractions(inscription);
    }

    @Test
    @DisplayName("enseignant : trouvé puis 404")
    void enseignant() {
        when(referentiel.enseignant("p1")).thenReturn(contact("p1"));
        when(referentiel.enseignant("p2")).thenThrow(mock(FeignException.NotFound.class));

        assertThat(service.enseignant("p1")).contains(contact("p1"));
        assertThat(service.enseignant("p2")).isEmpty();
    }

    @Test
    @DisplayName("enseignantResponsable : trouvé puis 404")
    void enseignantResponsable() {
        when(referentiel.enseignantResponsable("el1")).thenReturn(contact("p1"));
        when(referentiel.enseignantResponsable("el2")).thenThrow(mock(FeignException.NotFound.class));

        assertThat(service.enseignantResponsable("el1")).contains(contact("p1"));
        assertThat(service.enseignantResponsable("el2")).isEmpty();
    }

    @Test
    @DisplayName("coordonnateur : trouvé puis 404")
    void coordonnateur() {
        when(referentiel.coordonnateur("f1")).thenReturn(contact("c1"));
        when(referentiel.coordonnateur("f2")).thenThrow(mock(FeignException.NotFound.class));

        assertThat(service.coordonnateur("f1")).contains(contact("c1"));
        assertThat(service.coordonnateur("f2")).isEmpty();
        verify(inscription, never()).etudiant("f1");
    }
}
