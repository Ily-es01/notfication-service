CREATE TABLE evenement_traite
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    event_id        VARCHAR(100) NOT NULL,
    date_traitement DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_evenement_traite_event_id UNIQUE (event_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;