package com.notification.notification.repository;

import com.notification.notification.entity.PreferenceNotification;
import org.springframework.data.jpa.repository.JpaRepository;

/** La clé primaire est l'identifiant Keycloak du destinataire (String). */
public interface PreferenceNotificationRepository extends JpaRepository<PreferenceNotification, String> {
}
