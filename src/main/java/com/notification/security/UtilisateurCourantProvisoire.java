package com.notification.security;

import com.notification.common.exception.NonAuthentifieException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * PROVISOIRE : lit l'utilisateur dans les en-têtes X-Utilisateur-Id et X-Utilisateur-Roles.
 * À supprimer quand l'implémentation JWT de Wissal (B2) sera dans main.
 */
@Component
public class UtilisateurCourantProvisoire implements UtilisateurCourant {

    private HttpServletRequest requete() {
        ServletRequestAttributes attributs =
                (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        return attributs.getRequest();
    }

    @Override
    public String id() {
        String id = requete().getHeader("X-Utilisateur-Id");
        if (id == null || id.isBlank()) {
            throw new NonAuthentifieException();
        }
        return id;
    }

    @Override
    public boolean aLeRole(String role) {
        String roles = requete().getHeader("X-Utilisateur-Roles");
        if (roles == null) {
            return false;
        }
        return Arrays.stream(roles.split(","))
                .map(String::trim)
                .anyMatch(role::equals);
    }
}