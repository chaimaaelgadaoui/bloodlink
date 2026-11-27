package com.bloodlink.request.front;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import javax.crypto.SecretKey;

import com.bloodlink.request.client.CentreClient;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.repository.DemandeDonRepository;
import com.bloodlink.request.repository.DonRepository;
import com.bloodlink.request.repository.ReponseDonneurRepository;
import com.bloodlink.request.security.IdentiteResolver;
import com.bloodlink.request.service.DemandeService;
import com.bloodlink.request.service.DonService;
import com.bloodlink.request.service.ReponseService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** Securite de l'API frontend : JWT reellement verifie, roles et proprietaire de la demande [SCRUM-92]. */
@WebMvcTest(FrontApiController.class)
@Import(IdentiteResolver.class)
class FrontApiControllerTest {

    /** Cle generee pour le test : aucun secret ecrit dans le code. */
    private static final SecretKey CLE = Jwts.SIG.HS256.key().build();

    @DynamicPropertySource
    static void cleJwt(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> Encoders.BASE64.encode(CLE.getEncoded()));
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean private DemandeService demandeService;
    @MockitoBean private ReponseService reponseService;
    @MockitoBean private DonService donService;
    @MockitoBean private DemandeDonRepository demandeRepository;
    @MockitoBean private ReponseDonneurRepository reponseRepository;
    @MockitoBean private DonRepository donRepository;
    /** Position du centre (SCRUM-245) : faux client, aucun appel reseau pendant le test. */
    @MockitoBean private CentreClient centreClient;

    private static String token(SecretKey cle, String id, String role) {
        return "Bearer " + Jwts.builder().subject(id).claim("role", role).claim("email", "test@bloodlink.local")
                .signWith(cle).compact();
    }

    @Test
    void sansTokenRenvoie401() throws Exception {
        mvc.perform(get("/api/requests")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenFalsifieRenvoie401() throws Exception {
        SecretKey autreCle = Jwts.SIG.HS256.key().build();
        mvc.perform(get("/api/requests").header("Authorization", token(autreCle, "1", "CENTRE")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void centreVoitSesDemandes() throws Exception {
        when(demandeRepository.findByCentreIdOrderByDateCreationDesc(1L)).thenReturn(List.of());
        mvc.perform(get("/api/requests").header("Authorization", token(CLE, "1", "CENTRE")))
                .andExpect(status().isOk());
    }

    @Test
    void unDonneurNePeutPasCreerDeDemande() throws Exception {
        mvc.perform(post("/api/requests").header("Authorization", token(CLE, "2", "DONNEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"groupeSanguinDemande\":\"O-\",\"quantiteNecessaire\":2,\"urgence\":\"CRITIQUE\",\"dateExpiration\":\"2099-12-31\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unCentreNeVoitPasLesReponsesDUnAutreCentre() throws Exception {
        DemandeDon demandeDUnAutreCentre = mock(DemandeDon.class);
        when(demandeDUnAutreCentre.getCentreId()).thenReturn(99L);
        when(demandeRepository.findById(5L)).thenReturn(Optional.of(demandeDUnAutreCentre));
        mvc.perform(get("/api/requests/5/responses").header("Authorization", token(CLE, "1", "CENTRE")))
                .andExpect(status().isForbidden());
    }
}