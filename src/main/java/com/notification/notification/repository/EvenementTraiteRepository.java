package com.notification.notification.repository;

import com.notification.notification.entity.EvenementTraite;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvenementTraiteRepository extends JpaRepository<EvenementTraite, Long> {
    boolean existsByEventId(String eventId);
}