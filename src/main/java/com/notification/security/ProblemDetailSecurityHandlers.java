package com.notification.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Réponses 401 et 403 au format ProblemDetail (RFC 7807),
 * conformes à components/responses du contrat openapi.yaml.
 */
@Component
public class ProblemDetailSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private static final String MESSAGE_PAR_DEFAUT_SPRING = "Access Denied";

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException ex) throws IOException {
        ecrire(request, response, 401,
                "https://gestion.eniad/erreurs/non-authentifie",
                "Non authentifié",
                "Le jeton d'accès est absent, invalide ou expiré.",
                "NON_AUTHENTIFIE");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException ex) throws IOException {
        String detail = "Vous n'avez pas le droit d'accéder à cette ressource.";
        if (ex.getMessage() != null && !ex.getMessage().isBlank()
                && !MESSAGE_PAR_DEFAUT_SPRING.equals(ex.getMessage())) {
            detail = ex.getMessage();
        }
        ecrire(request, response, 403,
                "https://gestion.eniad/erreurs/acces-refuse",
                "Accès refusé",
                detail,
                "ACCES_REFUSE");
    }

    private void ecrire(HttpServletRequest request, HttpServletResponse response, int status,
                        String type, String title, String detail, String code) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        String json = "{"
                + "\"type\":\"" + echapper(type) + "\","
                + "\"title\":\"" + echapper(title) + "\","
                + "\"status\":" + status + ","
                + "\"detail\":\"" + echapper(detail) + "\","
                + "\"instance\":\"" + echapper(request.getRequestURI()) + "\","
                + "\"code\":\"" + echapper(code) + "\""
                + "}";
        response.getWriter().write(json);
    }

    private static String echapper(String texte) {
        return texte.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
