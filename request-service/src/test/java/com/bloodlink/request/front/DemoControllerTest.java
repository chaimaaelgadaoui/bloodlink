package com.bloodlink.request.front;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.Optional;

import javax.crypto.SecretKey;

import com.bloodlink.request.client.CentreClient;
import com.bloodlink.request.dto.CreerDemandeRequest;
import com.bloodlink.request.dto.DemandeResponse;
import com.bloodlink.request.security.IdentiteResolver;
import com.bloodlink.request.service.DemandeService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Bouton de demo AVEC le profil "demo" [SCRUM-93]. */
@WebMvcTest(DemoController.class)
@ActiveProfiles("demo")
@Import(IdentiteResolver.class)
class DemoControllerTest {

    private static final SecretKey CLE = Jwts.SIG.HS256.key().build();

    @DynamicPropertySource
    static void cleJwt(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> Encoders.BASE64.encode(CLE.getEncoded()));
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private DemandeService demandeService;
    @MockitoBean private CentreClient centreClient;

    private static String token(String id, String role) {
        return "Bearer " + Jwts.builder().subject(id).claim("role", role).claim("email", "test@bloodlink.local")
                .signWith(CLE).compact();
    }

    @Test
    void unCentreLanceLaDemo() throws Exception {
        when(centreClient.positionDuCentre(1L)).thenReturn(Optional.of(new CentreClient.Position(31.6295, -7.9811)));
        DemandeResponse creee = mock(DemandeResponse.class);
        when(creee.id()).thenReturn(42L);
        when(demandeService.creer(any())).thenReturn(creee);

        mvc.perform(post("/api/demo/demande-urgente").header("Authorization", token("1", "CENTRE")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.demandeId").value(42));

        ArgumentCaptor<CreerDemandeRequest> captor = ArgumentCaptor.forClass(CreerDemandeRequest.class);
        verify(demandeService).creer(captor.capture());
        CreerDemandeRequest d = captor.getValue();
        assertThat(d.centreId()).isEqualTo(1L);
        assertThat(d.groupeSanguin()).isEqualTo(FrontMapper.groupe("O-"));
        assertThat(d.quantiteRequise()).isEqualTo(2);
        assertThat(d.niveauUrgence()).isEqualTo(FrontMapper.urgence("CRITIQUE"));
        assertThat(d.latitude()).isEqualTo(31.6295);
        assertThat(d.longitude()).isEqualTo(-7.9811);
        assertThat(d.dateExpiration()).isBetween(LocalDateTime.now().plusHours(23), LocalDateTime.now().plusHours(25));
    }

    @Test
    void unDonneurNePeutPasLancerLaDemo() throws Exception {
        mvc.perform(post("/api/demo/demande-urgente").header("Authorization", token("2", "DONNEUR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(demandeService);
    }

    @Test
    void sansTokenRenvoie401() throws Exception {
        mvc.perform(post("/api/demo/demande-urgente")).andExpect(status().isUnauthorized());
        verifyNoInteractions(demandeService);
    }
}