CREATE TABLE preference_notification
(
    destinataire_id VARCHAR(64) NOT NULL,
    email_actif     BOOLEAN     NOT NULL DEFAULT TRUE,
    PRIMARY KEY (destinataire_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;