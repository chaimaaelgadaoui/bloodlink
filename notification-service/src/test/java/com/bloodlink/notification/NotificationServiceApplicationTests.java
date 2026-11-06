package com.bloodlink.notification;

import com.bloodlink.notification.entity.Notification;
import com.bloodlink.notification.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class NotificationServiceApplicationTests {

	@Autowired
	private NotificationRepository repository;

	@Test
	void contextLoads() {
	}

	@Test
	void saveAndReloadNotification() {
		Notification n = new Notification();
		n.setDonneurId(17L);
		n.setDemandeId(42L);
		n.setCanal("EMAIL");
		n.setDateEnvoi(LocalDateTime.now());
		n.setStatut("ENVOYE");

		Notification saved = repository.saveAndFlush(n);

		assertNotNull(saved.getId());
		Notification found = repository.findById(saved.getId()).orElseThrow();
		assertEquals(17L, found.getDonneurId());
		assertEquals(42L, found.getDemandeId());
		assertEquals("EMAIL", found.getCanal());
		assertEquals("ENVOYE", found.getStatut());
	}

}