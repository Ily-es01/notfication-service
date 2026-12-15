package com.notification.notification.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "preference_notification")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PreferenceNotification {

    /** Identifiant Keycloak du destinataire. */
    @Id
    @Column(name = "destinataire_id", length = 64)
    private String destinataireId;

    /** Par défaut, l'e-mail est actif. */
    @Builder.Default
    @Column(name = "email_actif", nullable = false)
    private boolean emailActif = true;
}