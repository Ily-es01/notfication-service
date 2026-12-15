package com.notification.notification.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Trace des événements Kafka déjà traités (idempotence).
 * La contrainte d'unicité sur event_id garantit qu'un même événement
 * ne produit qu'une seule notification.
 */
@Entity
@Table(name = "evenement_traite",
        uniqueConstraints = @UniqueConstraint(name = "uk_evenement_traite_event_id", columnNames = "event_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EvenementTraite {



    public EvenementTraite(String eventId) {
        this.eventId = eventId;
    }
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, length = 100)
    private String eventId;

    @Column(name = "date_traitement", nullable = false)
    private Instant dateTraitement;

    @PrePersist
    void avantCreation() {
        if (dateTraitement == null) {
            dateTraitement = Instant.now();
        }
    }
}