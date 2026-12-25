package com.bloodlink.request;

import com.bloodlink.request.security.FabriqueJetons;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = "spring.datasource.password=${DB_PASSWORD:bloodlink}")
class RequestServiceApplicationTests {

	// SCRUM-103 / RS256 : cle publique aleatoire a chaque lancement (aucun secret dans le code)
	@DynamicPropertySource
	static void cleJwtAleatoire(DynamicPropertyRegistry registry) {
		registry.add("jwt.cle-publique", FabriqueJetons::clePubliqueBase64);
	}

	@Test
	void contextLoads() {
	}

}
