package com.bloodlink.gateway;

import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class ApiGatewayApplicationTests {

	/**
	 * [SCRUM-103] La cle JWT n'a plus de valeur par defaut dans application.yaml :
	 * le test en genere une au hasard (ce n'est la cle d'aucun environnement reel).
	 */
	@DynamicPropertySource
	static void cleJwtDeTest(DynamicPropertyRegistry registre) {
		byte[] cle = new byte[64];
		new SecureRandom().nextBytes(cle);
		registre.add("jwt.secret", () -> Base64.getEncoder().encodeToString(cle));
	}

	@Test
	void contextLoads() {
	}

}
