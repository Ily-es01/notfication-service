package com.notification.pipeline;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import com.notification.client.AnnuaireService;
import com.notification.client.ContactDto;
import com.notification.common.response.PageDto;
import com.notification.notification.dto.NotificationEchecDto;
import com.notification.notification.entity.Notification;
import com.notification.notification.entity.PreferenceNotification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.repository.EvenementTraiteRepository;
import com.notification.notification.repository.NotificationRepository;
import com.notification.notification.repository.PreferenceNotificationRepository;
import com.notification.notification.service.NotificationService;
import com.notification.notification.service.RelanceNotificationScheduler;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;

/**
 * Tests d'intégration du pipeline complet (tâche A7) :
 * Kafka embarqué (@EmbeddedKafka) → Idempotence → Base H2 → E-mail (GreenMail) → Relances (A6) → ECHEC.
 */
@SpringBootTest(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer",
        "spring.kafka.producer.value-serializer=org.apache.kafka.common.serialization.StringSerializer"
})
@ActiveProfiles("test")
@EmbeddedKafka(
        partitions = 1,
        topics = {
                "reclamation-deposee",
                "reclamation-acceptee",
                "reclamation-rejetee",
                "decision-admission",
                "filiere-affectee",
                "resultats-publies",
                "note-modifiee",
                "redoublants-arretes",
                "alerte-echec-s9"
        }
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PipelineNotificationIntegrationTest {

    private static final int SMTP_PORT = trouverPortLibre();

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(
            new ServerSetup(SMTP_PORT, "127.0.0.1", ServerSetup.PROTOCOL_SMTP))
            .withConfiguration(GreenMailConfiguration.aConfig().withDisabledAuthentication())
            .withPerMethodLifecycle(false);

    @DynamicPropertySource
    static void smtpProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.mail.host", () -> "127.0.0.1");
        registry.add("spring.mail.port", () -> SMTP_PORT);
    }

    private static int trouverPortLibre() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de réserver un port SMTP libre pour les tests", e);
        }
    }

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private AnnuaireService annuaireService;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private EvenementTraiteRepository evenementTraiteRepository;

    @Autowired
    private PreferenceNotificationRepository preferenceRepository;

    @Autowired
    private RelanceNotificationScheduler relanceScheduler;

    @Autowired
    private NotificationService notificationService;

    @BeforeEach
    void preparer() throws Exception {
        notificationRepository.deleteAll();
        evenementTraiteRepository.deleteAll();
        preferenceRepository.deleteAll();
        if (!greenMail.isRunning()) {
            greenMail.start();
        }
        greenMail.purgeEmailFromAllMailboxes();
    }

    @Test
    void doublonKafkaNeCreeQuUneNotificationEtUnSeulEmail() throws Exception {
        String eventId = "evt-dup-" + UUID.randomUUID();
        when(annuaireService.enseignantResponsable("elem-42"))
                .thenReturn(Optional.of(new ContactDto("prof-42", "prof@eniad.test", "Benali", "Karim")));

        String json = """
                {
                  "eventId": "%s",
                  "eventType": "ReclamationDeposee",
                  "occurredAt": "2026-12-20T10:00:00Z",
                  "payload": { "elementId": "elem-42" }
                }
                """.formatted(eventId);

        // Envoi du même événement deux fois (doublon Kafka)
        kafkaTemplate.send("reclamation-deposee", eventId, json).get();
        kafkaTemplate.send("reclamation-deposee", eventId, json).get();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(evenementTraiteRepository.existsByEventId(eventId)).isTrue();
            assertThat(greenMail.getReceivedMessages()).hasSize(1);
            List<Notification> notifications = notificationRepository.findAll();
            assertThat(notifications).hasSize(2); // 1 EMAIL + 1 IN_APP
            assertThat(notifications).allSatisfy(n -> assertThat(n.getStatutEnvoi()).isEqualTo(StatutEnvoi.ENVOYEE));
        });

        // Laisse un court délai pour s'assurer que le doublon n'a rien créé de plus
        Thread.sleep(500);
        assertThat(notificationRepository.findAll()).hasSize(2);
        assertThat(greenMail.getReceivedMessages()).hasSize(1);

        Notification emailNotif = notificationRepository.findAll().stream()
                .filter(n -> n.getCanal() == Canal.EMAIL)
                .findFirst()
                .orElseThrow();
        assertThat(emailNotif.getDestinataireId()).isEqualTo("prof-42");
        assertThat(emailNotif.getDestinataireEmail()).isEqualTo("prof@eniad.test");
        assertThat(emailNotif.getTentatives()).isEqualTo(1);
        assertThat(emailNotif.getDateEnvoi()).isNotNull();
        assertThat(emailNotif.getProchaineTentative()).isNull();

        MimeMessage recu = greenMail.getReceivedMessages()[0];
        assertThat(recu.getSubject()).contains("Nouvelle réclamation");
        assertThat(GreenMailUtil.getBody(recu)).contains("/reclamations/a-traiter");
    }

    @Test
    void smtpArreteDeclencheRelancesPuisPasseEnStatutEchec() throws Exception {
        String eventId = "evt-smtp-down-" + UUID.randomUUID();
        when(annuaireService.etudiant("etu-99"))
                .thenReturn(Optional.of(new ContactDto("etu-kc-99", "etu99@eniad.test", "Alami", "Sara")));

        // Simule l'arrêt complet du serveur SMTP
        greenMail.stop();

        String json = """
                {
                  "eventId": "%s",
                  "eventType": "ReclamationAcceptee",
                  "occurredAt": "2026-12-20T11:00:00Z",
                  "payload": { "etudiantId": "etu-99" }
                }
                """.formatted(eventId);

        kafkaTemplate.send("reclamation-acceptee", eventId, json).get();

        // Tentative 1 (initiale) échoue → EN_ATTENTE, prochaine tentative dans ~1 min
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(evenementTraiteRepository.existsByEventId(eventId)).isTrue();
            Notification email = trouverParCanal(Canal.EMAIL);
            assertThat(email.getStatutEnvoi()).isEqualTo(StatutEnvoi.EN_ATTENTE);
            assertThat(email.getTentatives()).isEqualTo(1);
            assertThat(email.getProchaineTentative()).isNotNull();
            assertThat(email.getDerniereErreur()).isNotBlank();
        });

        // Le canal IN_APP ne dépend pas du SMTP et reste envoyé
        assertThat(trouverParCanal(Canal.IN_APP).getStatutEnvoi()).isEqualTo(StatutEnvoi.ENVOYEE);

        // Relance 1 (simule +1 min) → tentative 2, prochaine dans ~5 min
        avancerEcheanceEtRelancer();
        Notification apresRelance1 = trouverParCanal(Canal.EMAIL);
        assertThat(apresRelance1.getTentatives()).isEqualTo(2);
        assertThat(apresRelance1.getStatutEnvoi()).isEqualTo(StatutEnvoi.EN_ATTENTE);
        assertThat(apresRelance1.getProchaineTentative()).isAfter(Instant.now().plus(Duration.ofMinutes(4)));

        // Relance 2 (simule +5 min) → tentative 3, prochaine dans ~15 min
        avancerEcheanceEtRelancer();
        Notification apresRelance2 = trouverParCanal(Canal.EMAIL);
        assertThat(apresRelance2.getTentatives()).isEqualTo(3);
        assertThat(apresRelance2.getStatutEnvoi()).isEqualTo(StatutEnvoi.EN_ATTENTE);
        assertThat(apresRelance2.getProchaineTentative()).isAfter(Instant.now().plus(Duration.ofMinutes(14)));

        // Relance 3 (simule +15 min) → tentative 4, statut ECHEC définitif
        avancerEcheanceEtRelancer();
        Notification apresRelance3 = trouverParCanal(Canal.EMAIL);
        assertThat(apresRelance3.getTentatives()).isEqualTo(4);
        assertThat(apresRelance3.getStatutEnvoi()).isEqualTo(StatutEnvoi.ECHEC);
        assertThat(apresRelance3.getProchaineTentative()).isNull();

        // Visible dans GET /api/notifications/echecs
        PageDto<NotificationEchecDto> echecs = notificationService.emailsEnEchec(0, 20);
        assertThat(echecs.content()).hasSize(1);
        assertThat(echecs.content().get(0).id()).isEqualTo(apresRelance3.getId());
        assertThat(echecs.content().get(0).statutEnvoi()).isEqualTo(StatutEnvoi.ECHEC);
        assertThat(echecs.content().get(0).tentatives()).isEqualTo(4);
    }

    @Test
    void preferenceEmailDesactiveeEnvoieUniquementInApp() throws Exception {
        String eventId = "evt-optout-" + UUID.randomUUID();
        preferenceRepository.save(PreferenceNotification.builder()
                .destinataireId("etu-optout")
                .emailActif(false)
                .build());
        when(annuaireService.etudiant("etu-optout"))
                .thenReturn(Optional.of(new ContactDto("etu-optout", "optout@eniad.test", "Test", "User")));

        String json = """
                {
                  "eventId": "%s",
                  "eventType": "ReclamationAcceptee",
                  "occurredAt": "2026-12-20T12:00:00Z",
                  "payload": { "etudiantId": "etu-optout" }
                }
                """.formatted(eventId);

        kafkaTemplate.send("reclamation-acceptee", eventId, json).get();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertThat(evenementTraiteRepository.existsByEventId(eventId)).isTrue();
            List<Notification> notifications = notificationRepository.findAll();
            assertThat(notifications).hasSize(1);
            assertThat(notifications.get(0).getCanal()).isEqualTo(Canal.IN_APP);
            assertThat(notifications.get(0).getStatutEnvoi()).isEqualTo(StatutEnvoi.ENVOYEE);
        });

        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    private Notification trouverParCanal(Canal canal) {
        return notificationRepository.findAll().stream()
                .filter(n -> n.getCanal() == canal)
                .findFirst()
                .orElseThrow();
    }

    private void avancerEcheanceEtRelancer() {
        Notification email = trouverParCanal(Canal.EMAIL);
        email.setProchaineTentative(Instant.now().minusSeconds(1));
        notificationRepository.saveAndFlush(email);
        int traites = relanceScheduler.relancerEmailsEnAttente();
        assertThat(traites).isEqualTo(1);
    }
}
