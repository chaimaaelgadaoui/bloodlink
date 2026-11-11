package com.bloodlink.notification.repository;

import com.bloodlink.notification.entity.Canal;
import com.bloodlink.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /** Sert a ne pas traiter deux fois le meme evenement pour un donneur et un canal [SCRUM-68]. */
    boolean existsByEventIdAndDonneurIdAndCanal(String eventId, Long donneurId, Canal canal);

    /** Une seule confirmation de don par donId et par canal [SCRUM-83]. */
    boolean existsByDonIdAndCanal(Long donId, Canal canal);
}
