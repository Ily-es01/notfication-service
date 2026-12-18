package com.notification.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UtilisateurCourantJwtTest {

    private final UtilisateurCourantJwt utilisateur = new UtilisateurCourantJwt();

    @AfterEach
    void nettoyer() {
        SecurityContextHolder.clearContext();
    }

    private void connecter(String sub, String... roles) {
        Jwt jwt = Jwt.withTokenValue("jeton").header("alg", "none").subject(sub).build();
        List<GrantedAuthority> autorites = Arrays.stream(roles)
                .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, autorites, sub));
    }

    @Test
    void id_renvoie_le_sub_du_jeton() {
        connecter("utilisateur-123", "ETUDIANT");

        assertThat(utilisateur.id()).isEqualTo("utilisateur-123");
    }

    @Test
    void aLeRole_est_vrai_pour_un_role_present() {
        connecter("utilisateur-123", "SCOLARITE");

        assertThat(utilisateur.aLeRole("SCOLARITE")).isTrue();
    }

    @Test
    void aLeRole_est_faux_pour_un_role_absent() {
        connecter("utilisateur-123", "ETUDIANT");

        assertThat(utilisateur.aLeRole("SCOLARITE")).isFalse();
    }

    @Test
    void id_sans_utilisateur_connecte_leve_une_exception() {
        assertThatThrownBy(utilisateur::id)
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }
}
