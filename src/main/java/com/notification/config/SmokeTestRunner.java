package com.notification.config;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import com.notification.notification.entity.EvenementTraite;
import com.notification.notification.entity.Notification;
import com.notification.notification.entity.PreferenceNotification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

/**
 * Test de fumée des entités et des migrations Flyway.
 * Actif uniquement avec le profil "smoke" ; supprime les données qu'il crée.
 */
@Slf4j
@Component
@Profile("smoke")
public class SmokeTestRunner implements CommandLineRunner {

    private static final String USER_ID = "smoke-test-user";

    private final EntityManager em;
    private final TransactionTemplate tx;
    private int echecs = 0;

    private final ConfigurableApplicationContext ctx;

    public SmokeTestRunner(EntityManager em, PlatformTransactionManager txManager,
                           ConfigurableApplicationContext ctx) {
        this.em = em;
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