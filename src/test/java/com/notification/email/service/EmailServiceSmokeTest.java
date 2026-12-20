package com.notification.email.service;

import com.notification.email.dto.EmailDto;
import com.notification.email.exception.EnvoiEmailException;
import com.notification.messaging.event.MessageNotification;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** EmailService sans serveur SMTP : JavaMailSender et moteur de modèle simulés. */
@DisplayName("SMOKE EmailService")
class EmailServiceSmokeTest {

    private JavaMailSender expediteur;
    private EmailTemplateService modeles;
    private MimeMessage mime;
    private EmailService service;

    @BeforeEach
    void preparer() {
        expediteur = mock(JavaMailSender.class);
        modeles = mock(EmailTemplateService.class);
        mime = new MimeMessage(Session.getInstance(new Properties()));
        when(expediteur.createMimeMessage()).thenReturn(mime);
        when(modeles.rendre(any(), any(), any())).thenReturn("<html>corps-html</html>");
        service = new EmailService(expediteur, modeles, "no-reply@eniad.test", "http://localhost:4200/");
    }

    /** Rassemble le texte de toutes les parties (texte brut + HTML) d'un message multipart. */
    private static String texteComplet(Object contenu) throws Exception {
        if (contenu instanceof String s) {
            return s + "\n";
        }
        if (contenu instanceof Multipart m) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < m.getCount(); i++) {
                sb.append(texteComplet(m.getBodyPart(i).getContent()));
            }
            return sb.toString();
        }
        return "";
    }

    @Test
    @DisplayName("envoyer(message) : sujet, expéditeur, destinataire, lien complet et paramètres remplacés")
    void envoyer_message() throws Exception {
        service.envoyer("etu@exemple.ma", MessageNotification.RESULTATS_PUBLIES_PROVISOIRES,
                Map.of("dateLimite", "30/06/2026"));

        verify(expediteur).send(mime);
        assertThat(mime.getSubject()).isEqualTo("Vos notes sont disponibles");
        assertThat(mime.getFrom()[0].toString()).contains("no-reply@eniad.test");
        assertThat(mime.getAllRecipients()[0].toString()).isEqualTo("etu@exemple.ma");

        String contenu = texteComplet(mime.getContent());
        assertThat(contenu).contains("30/06/2026").contains("http://localhost:4200/notes")
                .contains("<html>corps-html</html>");
        verify(modeles).rendre(eq("Vos notes sont disponibles"),
                eq("Vos notes sont disponibles. Vous pouvez déposer une réclamation jusqu'au 30/06/2026."),
                eq("http://localhost:4200/notes"));
    }

    @Test
    @DisplayName("envoyer(message, null) : accepté quand le message n'a pas de paramètre")
    void envoyer_parametresNull() {
        service.envoyer("ens@exemple.ma", MessageNotification.RECLAMATION_DEPOSEE, null);

        verify(expediteur).send(mime);
    }

    @Test
    @DisplayName("envoyer(EmailDto) : erreur SMTP -> EnvoiEmailException avec le destinataire")
    void envoyer_echecSmtp() {
        doThrow(new MailSendException("smtp arrêté")).when(expediteur).send(any(MimeMessage.class));

        assertThatThrownBy(() -> service.envoyer(new EmailDto("etu@exemple.ma", "Sujet", "<p>h</p>", "t")))
                .isInstanceOf(EnvoiEmailException.class)
                .hasMessageContaining("etu@exemple.ma");
    }

    @Test
    @DisplayName("lienComplet : un seul / entre l'adresse de l'application et le chemin")
    void lienComplet() {
        assertThat(service.lienComplet("/notes")).isEqualTo("http://localhost:4200/notes");

        EmailService sansSlash = new EmailService(expediteur, modeles, "a@b.c", "http://localhost:4200");
        assertThat(sansSlash.lienComplet("/notes")).isEqualTo("http://localhost:4200/notes");
    }
}
