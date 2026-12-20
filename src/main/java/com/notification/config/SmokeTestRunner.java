package com.notification.config;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import com.notification.notification.entity.EvenementTraite;
import com.notification.notification.entity.Notification;
import com.notification.notification.entity.PreferenceNotification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import com.notification.notification.repository.EvenementTraiteRepository;
import com.notification.notification.repository.NotificationRepository;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Test de fumée des entités, des migrations Flyway et des repositories (requêtes dérivées et @Query).
 * Actif uniquement avec le profil "smoke" ; supprime les données qu'il crée.
 * Le résultat est écrit dans un fichier texte (voir application-smoke.yml : logging.file.name).
 */
@Slf4j
@Component
@Profile("smoke")
public class SmokeTestRunner implements CommandLineRunner {

    private static final String USER_ID = "smoke-test-user";

    private final EntityManager em;
    private final NotificationRepository notificationRepository;
    private final EvenementTraiteRepository evenementRepository;
    private final TransactionTemplate tx;
    private int echecs = 0;

    private final ConfigurableApplicationContext ctx;

    public SmokeTestRunner(EntityManager em, NotificationRepository notificationRepository,
                           EvenementTraiteRepository evenementRepository,
                           PlatformTransactionManager txManager, ConfigurableApplicationContext ctx) {
        this.em = em;
        this.notificationRepository = notificationRepository;
        this.evenementRepository = evenementRepository;
        this.tx = new TransactionTemplate(txManager);
        this.ctx = ctx;
    }

    @Override
    public void run(String... args) {
        String eventId = "smoke-" + UUID.randomUUID();
        log.info("=== Smoke test notification-service ===");
        nettoyer(eventId);
        try {
            executer("Notification", this::testNotification);
            executer("PreferenceNotification", this::testPreference);
            executer("EvenementTraite (idempotence)", () -> testEvenementTraite(eventId));
            executer("Repositories (requêtes)", () -> testRepositories(eventId));
            executer("Contraintes CHECK de la base", this::testContraintesCheck);
        } finally {
            nettoyer(eventId);
        }
        if (echecs == 0) {
            log.info("=== TOUT EST OK ===");
        } else {
            log.error("=== {} VERIFICATION(S) EN ECHEC ===", echecs);
        }
        int code = SpringApplication.exit(ctx, () -> echecs == 0 ? 0 : 1);
        System.exit(code);
    }

    private void testNotification() {
        Notification cree = tx.execute(s -> {
            Notification n = Notification.builder()
                    .destinataireId(USER_ID)
                    .destinataireEmail("smoke@test.local")
                    .canal(Canal.EMAIL)
                    .type("TEST_SMOKE")
                    .titre("Titre é à ç")
                    .message("Réclamation déposée : message de test avec accents")
                    .lien("/reclamations/1")
                    .build();
            em.persist(n);
            return n;
        });
        verifier("id généré", cree.getId() != null);
        verifier("dateCreation remplie automatiquement", cree.getDateCreation() != null);

        Notification relue = tx.execute(s -> em.find(Notification.class, cree.getId()));
        verifier("statutEnvoi par défaut = EN_ATTENTE", relue.getStatutEnvoi() == StatutEnvoi.EN_ATTENTE);
        verifier("canal relu = EMAIL", relue.getCanal() == Canal.EMAIL);
        verifier("lue = false par défaut", !relue.isLue());
        verifier("tentatives = 0 par défaut", relue.getTentatives() == 0);
        verifier("accents conservés", "Titre é à ç".equals(relue.getTitre()));

        verifier("1 notification non lue", compterNonLues() == 1L);
        tx.executeWithoutResult(s -> em.find(Notification.class, cree.getId()).setLue(true));
        verifier("0 notification non lue après lecture", compterNonLues() == 0L);
    }

    private void testPreference() {
        tx.executeWithoutResult(s ->
                em.persist(PreferenceNotification.builder().destinataireId(USER_ID).build()));
        PreferenceNotification p = tx.execute(s -> em.find(PreferenceNotification.class, USER_ID));
        verifier("préférence créée, e-mail actif par défaut", p != null && p.isEmailActif());
    }

    private void testEvenementTraite(String eventId) {
        tx.executeWithoutResult(s ->
                em.persist(EvenementTraite.builder().eventId(eventId).build()));
        log.info("   premier eventId enregistré : {}", eventId);

        boolean doublonRefuse = false;
        try {
            tx.executeWithoutResult(s ->
                    em.persist(EvenementTraite.builder().eventId(eventId).build()));
        } catch (RuntimeException e) {
            doublonRefuse = true;
            log.info("   doublon refusé comme prévu ({})", e.getClass().getSimpleName());
        }
        verifier("eventId en double refusé (contrainte d'unicité)", doublonRefuse);
    }

    private Notification notif(String titre, Instant date, StatutEnvoi statut) {
        return Notification.builder()
                .destinataireId(USER_ID)
                .canal(Canal.EMAIL)
                .type("TEST_SMOKE")
                .titre(titre)
                .message("message")
                .dateCreation(date)
                .statutEnvoi(statut)
                .build();
    }

    private void testRepositories(String eventId) {
        Instant maintenant = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        tx.executeWithoutResult(s -> {
            em.persist(notif("ancienne", maintenant.minusSeconds(120), StatutEnvoi.EN_ATTENTE));
            em.persist(notif("milieu", maintenant.minusSeconds(60), StatutEnvoi.EN_ATTENTE));
            em.persist(notif("recente", maintenant, StatutEnvoi.ECHEC));
        });
        tx.executeWithoutResult(s -> {
            Notification lue = em.createQuery(
                    "select n from Notification n where n.destinataireId = :d and n.titre = 'ancienne'",
                    Notification.class).setParameter("d", USER_ID).getSingleResult();
            lue.setLue(true);
        });

        var page1 = notificationRepository.findByDestinataireIdOrderByDateCreationDesc(
                USER_ID, org.springframework.data.domain.PageRequest.of(0, 2));
        verifier("findByDestinataireId : 3 éléments au total", page1.getTotalElements() == 3);
        verifier("findByDestinataireId : page de 2, la plus récente d'abord",
                page1.getContent().size() == 2 && "recente".equals(page1.getContent().get(0).getTitre()));

        var nonLues = notificationRepository.findByDestinataireIdAndLueFalseOrderByDateCreationDesc(
                USER_ID, org.springframework.data.domain.PageRequest.of(0, 20));
        verifier("findBy...LueFalse : 2 non lues", nonLues.getTotalElements() == 2);
        verifier("countByDestinataireIdAndLueFalse = 2", notificationRepository.countByDestinataireIdAndLueFalse(USER_ID) == 2L);

        var echecs = notificationRepository.findByStatutEnvoiOrderByDateCreationDesc(
                StatutEnvoi.ECHEC, org.springframework.data.domain.PageRequest.of(0, 100));
        verifier("findByStatutEnvoi(ECHEC) contient la notification en échec",
                echecs.getContent().stream().anyMatch(n -> USER_ID.equals(n.getDestinataireId())
                        && "recente".equals(n.getTitre())));

        Integer modifiees = tx.execute(s -> notificationRepository.marquerToutesLues(USER_ID));
        verifier("marquerToutesLues : 2 lignes modifiées", modifiees != null && modifiees == 2);
        verifier("0 non lue après marquerToutesLues", notificationRepository.countByDestinataireIdAndLueFalse(USER_ID) == 0L);

        tx.executeWithoutResult(s -> em.persist(EvenementTraite.builder().eventId(eventId).build()));
        verifier("existsByEventId : true pour un id enregistré", evenementRepository.existsByEventId(eventId));
        verifier("existsByEventId : false pour un id inconnu", !evenementRepository.existsByEventId("inconnu-" + eventId));
    }

    private void testContraintesCheck() {
        boolean refuse = false;
        try {
            tx.executeWithoutResult(s -> em.createNativeQuery(
                    "insert into notification (destinataire_id, canal, type, titre, message) "
                            + "values ('" + USER_ID + "', 'SMS', 'T', 'T', 'M')").executeUpdate());
        } catch (RuntimeException e) {
            refuse = true;
            log.info("   canal 'SMS' refusé comme prévu ({})", e.getClass().getSimpleName());
        }
        verifier("CHECK ck_notification_canal : un canal inconnu est refusé", refuse);
    }

    private long compterNonLues() {
        return tx.execute(s -> em.createQuery(
                        "select count(n) from Notification n where n.destinataireId = :d and n.lue = false",
                        Long.class)
                .setParameter("d", USER_ID)
                .getSingleResult());
    }

    private void nettoyer(String eventId) {
        tx.executeWithoutResult(s -> {
            em.createQuery("delete from Notification n where n.destinataireId = :d")
                    .setParameter("d", USER_ID).executeUpdate();
            em.createQuery("delete from PreferenceNotification p where p.destinataireId = :d")
                    .setParameter("d", USER_ID).executeUpdate();
            em.createQuery("delete from EvenementTraite e where e.eventId = :e")
                    .setParameter("e", eventId).executeUpdate();
        });
    }

    private void executer(String nom, Runnable test) {
        log.info("--- {} ---", nom);
        try {
            test.run();
        } catch (Exception e) {
            echecs++;
            log.error("[ECHEC] {} : {}", nom, e.toString(), e);
        }
    }

    private void verifier(String libelle, boolean ok) {
        if (ok) {
            log.info("[OK]    {}", libelle);
        } else {
            echecs++;
            log.error("[ECHEC] {}", libelle);
        }
    }
}