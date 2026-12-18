package com.notification.security;

import org.springframework.context.annotation.Primary;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Vraie implémentation de UtilisateurCourant, à partir du JWT Keycloak.
 * @Primary : elle est choisie à la place de UtilisateurCourantProvisoire.
 */
@Component
@Primary
public class UtilisateurCourantJwt implements UtilisateurCourant {

    @Override
    public String id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            throw new AuthenticationCredentialsNotFoundException("Aucun utilisateur authentifié");
        }
        if (auth.getPrincipal() instanceof Jwt jwt) {
            return jwt.getSubject();
        }
        return auth.getName();
    }

    @Override
    public boolean aLeRole(String role) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return false;
        }
        String attendu = "ROLE_" + role;
        return auth.getAuthorities().stream()
                .anyMatch(autorite -> attendu.equals(autorite.getAuthority()));
    }
}
