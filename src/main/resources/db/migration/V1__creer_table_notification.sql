CREATE TABLE notification
(
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    destinataire_id    VARCHAR(64)  NOT NULL,
    destinataire_email VARCHAR(255),
    canal              VARCHAR(20)  NOT NULL,
    type               VARCHAR(60)  NOT NULL,
    titre              VARCHAR(255) NOT NULL,
    message            TEXT         NOT NULL,
    lien               VARCHAR(500),
    lue                BOOLEAN      NOT NULL DEFAULT FALSE,
    date_creation      DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    date_envoi         DATETIME(6),
    statut_envoi       VARCHAR(20)  NOT NULL DEFAULT 'EN_ATTENTE',
    tentatives         INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT ck_notification_canal
        CHECK (canal IN ('EMAIL', 'IN_APP')),
    CONSTRAINT ck_notification_statut_envoi
        CHECK (statut_envoi IN ('EN_ATTENTE', 'ENVOYEE', 'ECHEC'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- GET /api/notifications/moi : plus récentes d'abord
CREATE INDEX idx_notification_destinataire_date
    ON notification (destinataire_id, date_creation DESC);

-- Compteur de non lues et filtre ?nonLues=true
CREATE INDEX idx_notification_destinataire_lue
    ON notification (destinataire_id, lue);

-- Relances d'envoi et GET /api/notifications/echecs
CREATE INDEX idx_notification_canal_statut
    ON notification (canal, statut_envoi);