package com.notification.security;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Implémentation de UtilisateurCourant à partir du JWT Keycloak :
 * id() renvoie le "sub" du jeton, aLeRole() lit les rôles du realm.
 */
@Component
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
