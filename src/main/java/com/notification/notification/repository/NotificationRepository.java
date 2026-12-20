package com.notification.notification.repository;

import com.notification.notification.entity.Notification;
import com.notification.notification.enums.Canal;
import com.notification.notification.enums.StatutEnvoi;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** GET /moi : toutes mes notifications, les plus récentes d'abord. */
    Page<Notification> findByDestinataireIdOrderByDateCreationDesc(String destinataireId, Pageable pageable);

    /** GET /moi?nonLues=true : seulement les non lues. */
    Page<Notification> findByDestinataireIdAndLueFalseOrderByDateCreationDesc(String destinataireId, Pageable pageable);

    /** GET /moi/compteur. */
    long countByDestinataireIdAndLueFalse(String destinataireId);

    /** PATCH /moi/toutes-lues : une seule requête UPDATE au lieu de charger chaque notification. */
    @Modifying(clearAutomatically = true)
    @Query("update Notification n set n.lue = true where n.destinataireId = :destinataireId and n.lue = false")
    int marquerToutesLues(@Param("destinataireId") String destinataireId);

    /** GET /echecs : les e-mails dans un statut donné (ECHEC), les plus récents d'abord. */
    Page<Notification> findByStatutEnvoiOrderByDateCreationDesc(StatutEnvoi statutEnvoi, Pageable pageable);

    /** Relance planifiée (A6) : notifications d'un canal en attente et arrivées à échéance, les plus anciennes d'abord. */
    List<Notification> findByCanalAndStatutEnvoiAndProchaineTentativeLessThanEqualOrderByProchaineTentativeAsc(
            Canal canal,
            StatutEnvoi statutEnvoi,
            Instant maintenant,
            Pageable pageable);
}