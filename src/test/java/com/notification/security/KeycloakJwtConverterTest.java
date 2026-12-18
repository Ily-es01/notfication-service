package com.notification.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakJwtConverterTest {

    private final KeycloakJwtConverter convertisseur = new KeycloakJwtConverter();

    private Jwt jwt(Map<String, Object> claims) {
        return Jwt.withTokenValue("jeton")
                .header("alg", "none")
                .subject("utilisateur-123")
                .claims(c -> c.putAll(claims))
                .build();
    }

    @Test
    void les_roles_du_realm_deviennent_des_autorites_ROLE() {
        Jwt jwt = jwt(Map.of("realm_access", Map.of("roles", List.of("SCOLARITE", "ETUDIANT"))));

        AbstractAuthenticationToken authentification = convertisseur.convert(jwt);

        assertThat(authentification.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_SCOLARITE", "ROLE_ETUDIANT");
    }

    @Test
    void le_nom_de_l_utilisateur_est_le_sub() {
        AbstractAuthenticationToken authentification = convertisseur.convert(jwt(Map.of()));

        assertThat(authentification.getName()).isEqualTo("utilisateur-123");
    }

    @Test
    void sans_realm_access_il_n_y_a_aucune_autorite() {
        AbstractAuthenticationToken authentification = convertisseur.convert(jwt(Map.of()));

        assertThat(authentification.getAuthorities()).isEmpty();
    }
}
