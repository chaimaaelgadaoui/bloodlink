package com.bloodlink.request.front;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import javax.crypto.SecretKey;

import com.bloodlink.request.client.CentreClient;
import com.bloodlink.request.security.IdentiteResolver;
import com.bloodlink.request.service.DemandeService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** SANS le profil "demo" (comme en production) : l'endpoint n'existe pas [SCRUM-93]. */
@WebMvcTest(DemoController.class)
@Import(IdentiteResolver.class)
class DemoControllerSansProfilTest {

    private static final SecretKey CLE = Jwts.SIG.HS256.key().build();

    @DynamicPropertySource
    static void cleJwt(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> Encoders.BASE64.encode(CLE.getEncoded()));
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private DemandeService demandeService;
    @MockitoBean private CentreClient centreClient;

    @Test
    void sansProfilDemoLEndpointNExistePas() throws Exception {
        String token = "Bearer " + Jwts.builder().subject("1").claim("role", "CENTRE").signWith(CLE).compact();
        mvc.perform(post("/api/demo/demande-urgente").header("Authorization", token))
                .andExpect(status().isNotFound());
    }
}