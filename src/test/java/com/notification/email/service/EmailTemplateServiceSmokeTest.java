package com.notification.email.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static org.assertj.core.api.Assertions.assertThat;

/** Rend le VRAI modèle templates/email/notification.html (et ses fragments) avec un moteur Thymeleaf minimal. */
@DisplayName("SMOKE EmailTemplateService (rendu HTML réel)")
class EmailTemplateServiceSmokeTest {

    private EmailTemplateService service;

    @BeforeEach
    void preparer() {
        ClassLoaderTemplateResolver resolveur = new ClassLoaderTemplateResolver();
        resolveur.setPrefix("templates/");
        resolveur.setSuffix(".html");
        resolveur.setTemplateMode(TemplateMode.HTML);
        resolveur.setCharacterEncoding("UTF-8");
        TemplateEngine moteur = new TemplateEngine();
        moteur.setTemplateResolver(resolveur);
        service = new EmailTemplateService(moteur, "ENIAD", "Gestion de la scolarité");
    }

    @Test
    @DisplayName("rendre : titre, message, lien, sceau, nom d'application, en-tête et pied présents")
    void rendre() {
        String html = service.rendre("Vos notes sont disponibles", "Connectez-vous.", "http://localhost:4200/notes");

        assertThat(html)
                .contains("Vos notes sont disponibles")
                .contains("Connectez-vous.")
                .contains("href=\"http://localhost:4200/notes\"")
                .contains("ENIAD")
                .contains("Gestion de la scolarité")
                .contains("merci de ne pas y répondre")
                .doesNotContain("th:text")
                .doesNotContain("${");
    }

    @Test
    @DisplayName("rendre : le HTML injecté dans le titre ou le message est échappé")
    void rendre_echappeLeHtml() {
        String html = service.rendre("<script>alert(1)</script>", "<b>gras</b>", "http://localhost:4200/");

        assertThat(html).doesNotContain("<script>alert(1)</script>").doesNotContain("<b>gras</b>");
        assertThat(html).contains("&lt;script&gt;").contains("&lt;b&gt;gras&lt;/b&gt;");
    }
}
