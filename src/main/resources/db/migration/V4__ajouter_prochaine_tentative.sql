-- A6 : planification des nouvelles tentatives d'envoi (1, 5 et 15 min) puis statut ECHEC.
ALTER TABLE notification
    ADD COLUMN prochaine_tentative DATETIME(6) NULL,
    ADD COLUMN derniere_erreur     VARCHAR(500) NULL;

-- Relances planifiées : recherche rapide des e-mails EN_ATTENTE arrivés à échéance
CREATE INDEX idx_notification_relance
    ON notification (canal, statut_envoi, prochaine_tentative);
