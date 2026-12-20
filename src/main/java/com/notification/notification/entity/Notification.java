package com.notification.notification.entity;

import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "notification")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identifiant Keycloak (claim "sub") du destinataire. */
    @Column(name = "destinataire_id", nullable = false, length = 64)
    private String destinataireId;

    @Column(name = "destinataire_email")
    private String destinataireEmail;

    // VARCHAR explicite : sans cela, Hibernate attend un type ENUM natif sur MySQL
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Canal canal;

    /** Type métier (ex. RECLAMATION_DEPOSEE, NOTE_MODIFIEE...). */
    @Column(nullable = false, length = 60)
    private String type;

    @Column(nullable = false)
    private String titre;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    /** Lien relatif vers l'application. */
    @Column(length = 500)
    private String lien;

    @Builder.Default
    @Column(nullable = false)
    private boolean lue = false;

    @Column(name = "date_creation", nullable = false)
    private Instant dateCreation;

    @Column(name = "date_envoi")
    private Instant dateEnvoi;

    @Builder.Default
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Enumerated(EnumType.STRING)
    @Column(name = "statut_envoi", nullable = false, length = 20)
    private StatutEnvoi statutEnvoi = StatutEnvoi.EN_ATTENTE;

    @Builder.Default
    @Column(nullable = false)
    private int tentatives = 0;

    /** Date de la prochaine tentative d'envoi (null si envoyé, en échec définitif ou immédiat). */
    @Column(name = "prochaine_tentative")
    private Instant prochaineTentative;

    /** Message court de la dernière erreur d'envoi (utile pour le suivi scolarité). */
    @Column(name = "derniere_erreur", length = 500)
    private String derniereErreur;

    @PrePersist
    void avantCreation() {
        if (dateCreation == null) {
            dateCreation = Instant.now();
        }
    }
}