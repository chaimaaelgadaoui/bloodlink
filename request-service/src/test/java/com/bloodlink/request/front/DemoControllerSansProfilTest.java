package com.bloodlink.request.front;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bloodlink.request.client.CentreClient;
import com.bloodlink.request.security.IdentiteResolver;
import com.bloodlink.request.security.FabriqueJetons;
import com.bloodlink.request.service.DemandeService;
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

    @DynamicPropertySource
    static void cleJwt(DynamicPropertyRegistry registry) {
        registry.add("jwt.cle-publique", FabriqueJetons::clePubliqueBase64);
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private DemandeService demandeService;
    @MockitoBean private CentreClient centreClient;

    @Test
    void sansProfilDemoLEndpointNExistePas() throws Exception {
        String token = "Bearer " + FabriqueJetons.jeton("1", "CENTRE");
        mvc.perform(post("/api/demo/demande-urgente").header("Authorization", token))
                .andExpect(status().isNotFound());
    }
}
