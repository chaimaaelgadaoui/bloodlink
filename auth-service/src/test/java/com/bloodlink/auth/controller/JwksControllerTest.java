package com.bloodlink.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.bloodlink.auth.service.JwtService;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** [RS256] L'endpoint JWKS ne renvoie que la cle publique, avec un cache court. */
class JwksControllerTest {

    @Test
    @SuppressWarnings("unchecked")
    void renvoieLaClePubliqueEnJwks() throws Exception {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
        generateur.initialize(2048);
        String clePrivee = Base64.getEncoder().encodeToString(generateur.generateKeyPair().getPrivate().getEncoded());
        JwtService jwtService = new JwtService(clePrivee, JwtService.EMETTEUR_PAR_DEFAUT, 3_600_000);

        ResponseEntity<Map<String, Object>> reponse = new JwksController(jwtService).jwks();

        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(reponse.getHeaders().getCacheControl()).contains("max-age=300").contains("public");
        Map<String, Object> jwk = ((List<Map<String, Object>>) reponse.getBody().get("keys")).get(0);
        assertThat(jwk).containsEntry("kid", jwtService.getKid()).doesNotContainKeys("d", "p", "q", "dp", "dq", "qi");
    }
}
