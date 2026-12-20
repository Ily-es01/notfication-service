package com.notification.email.service;

import com.notification.email.dto.EmailDto;
import com.notification.email.exception.EnvoiEmailException;
import com.notification.messaging.event.MessageNotification;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Envoi des e-mails par JavaMailSender (MailHog ou Mailpit en développement).
 * Le texte vient uniquement de MessageNotification : aucune note n'est jamais écrite dans un e-mail,
 * l'utilisateur est renvoyé vers l'application par un lien. Ne passez jamais de note dans les paramètres.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender expediteur;
    private final EmailTemplateService modeles;
    private final String adresseExpediteur;
    private final String urlApplication;

    public EmailService(JavaMailSender expediteur,
                        EmailTemplateService modeles,
                        @Value("${notification.mail.from:no-reply@eniad.test}") String adresseExpediteur,
                        @Value("${notification.mail.app-url:http://localhost:4200}") String urlApplication) {
        this.expediteur = expediteur;
        this.modeles = modeles;
        this.adresseExpediteur = adresseExpediteur;
        this.urlApplication = urlApplication;
    }

    /**
     * Prépare et envoie l'e-mail d'un événement.
     *
     * @param parametres valeurs des {accolades} du message (ex. dateLimite) ; peut être null
     * @throws EnvoiEmailException si le serveur SMTP ne répond pas
     */
    public void envoyer(String destinataire, MessageNotification message, Map<String, String> parametres) {
        String titre = message.titre();
        String texte = message.message(parametres == null ? Map.of() : parametres);
        envoyerNotification(destinataire, titre, texte, message.lien());
    }

    /**
     * Prépare et envoie un e-mail à partir d'une notification déjà persistée (utilisé par le pipeline et la relance A6).
     *
     * @throws EnvoiEmailException si le serveur SMTP ne répond pas
     */
    public void envoyerNotification(String destinataire, String titre, String texte, String lienRelatif) {
        String lien = lienComplet(lienRelatif == null ? "" : lienRelatif);
        envoyer(new EmailDto(destinataire, titre,
                modeles.rendre(titre, texte, lien),
                versTexte(titre, texte, lien)));
    }

    public void envoyer(EmailDto email) {
        try {
            MimeMessage mime = expediteur.createMimeMessage();
            MimeMessageHelper aide = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
            aide.setFrom(adresseExpediteur);
            aide.setTo(email.destinataire());
            aide.setSubject(email.sujet());
            aide.setText(email.texte(), email.html());
            expediteur.send(mime);
            log.info("E-mail envoyé : {}", email.sujet());
        } catch (MessagingException | MailException e) {
            throw new EnvoiEmailException(email.destinataire(), e);
        }
    }

    /** Adresse de l'application + chemin relatif du message. */
    String lienComplet(String lienRelatif) {
        String base = urlApplication.endsWith("/")
                ? urlApplication.substring(0, urlApplication.length() - 1)
                : urlApplication;
        return base + lienRelatif;
    }

    private static String versTexte(String titre, String message, String lien) {
        return titre + "\n\n" + message
                + "\n\nOuvrir l'application : " + lien
                + "\n\nCe message est envoyé automatiquement, merci de ne pas y répondre.";
    }
}