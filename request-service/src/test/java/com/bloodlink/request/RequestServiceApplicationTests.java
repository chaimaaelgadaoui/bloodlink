package com.bloodlink.request;

import java.security.SecureRandom;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = "spring.datasource.password=${DB_PASSWORD:bloodlink}")
class RequestServiceApplicationTests {

	// SCRUM-103 : cle JWT aleatoire a chaque lancement (aucun secret dans le code)
	@DynamicPropertySource
	static void cleJwtAleatoire(DynamicPropertyRegistry registry) {
		byte[] cle = new byte[64];
		new SecureRandom().nextBytes(cle);
		registry.add("jwt.secret", () -> Base64.getEncoder().encodeToString(cle));
	}

	@Test
	void contextLoads() {
	}

}
