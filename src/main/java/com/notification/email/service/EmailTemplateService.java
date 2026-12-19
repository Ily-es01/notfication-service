package com.notification.email.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.util.Locale;

/** Fabrique le HTML d'un e-mail à partir des modèles Thymeleaf de templates/email/. */
@Service
public class EmailTemplateService {

    private final ITemplateEngine moteur;
    private final String sceau;
    private final String nomApplication;

    public EmailTemplateService(ITemplateEngine moteur,
                                @Value("${notification.mail.sceau:ENIAD}") String sceau,
                                @Value("${notification.mail.nom-application:Gestion de la scolarité}") String nomApplication) {
        this.moteur = moteur;
        this.sceau = sceau;
        this.nomApplication = nomApplication;
    }

    public String rendre(String titre, String message, String lien) {
        Context contexte = new Context(Locale.FRENCH);
        contexte.setVariable("titre", titre);
        contexte.setVariable("message", message);
        contexte.setVariable("lien", lien);
        contexte.setVariable("sceau", sceau);
        contexte.setVariable("nomApplication", nomApplication);
        return moteur.process("email/notification", contexte);
    }
}