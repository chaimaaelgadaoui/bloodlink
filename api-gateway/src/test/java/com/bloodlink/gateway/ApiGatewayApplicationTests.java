package com.bloodlink.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class ApiGatewayApplicationTests {

	/**
	 * [SCRUM-103] La cle JWT n'a pas de valeur par defaut dans application.yaml :
	 * [RS256] le test utilise une cle publique generee au hasard (celle d'aucun environnement reel).
	 */
	@DynamicPropertySource
	static void cleJwtDeTest(DynamicPropertyRegistry registre) {
		registre.add("jwt.cle-publique", FabriqueJetons::clePubliqueBase64);
	}

	@Test
	void contextLoads() {
	}

}
