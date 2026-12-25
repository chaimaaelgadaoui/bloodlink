package com.bloodlink.request.front;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import javax.crypto.SecretKey;

import com.bloodlink.request.client.CentreClient;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.enums.GroupeSanguin;
import com.bloodlink.request.enums.NiveauUrgence;
import com.bloodlink.request.enums.StatutDemande;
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

    private static DemandeDon demandeOuverte(Long id, Long centreId) {
        DemandeDon d = mock(DemandeDon.class);
        when(d.getId()).thenReturn(id);
        when(d.getCentreId()).thenReturn(centreId);
        when(d.getGroupeSanguin()).thenReturn(GroupeSanguin.A_POSITIF);
        when(d.getNiveauUrgence()).thenReturn(NiveauUrgence.CRITIQUE);
        when(d.getStatut()).thenReturn(StatutDemande.EN_ATTENTE);
        when(d.getQuantiteRequise()).thenReturn(2);
        when(d.getDateCreation()).thenReturn(LocalDateTime.now().minusHours(id));
        return d;
    }

    /** Constat SCRUM-256 : l'alerte affichait "#4" (id du compte) au lieu du nom et de l'adresse du centre. */
    @Test
    void leDonneurVoitLeNomEtLAdresseDuCentreDansSesAlertes() throws Exception {
        // Demandes preparees AVANT le when(...) : Mockito interdit un when(...) a l'interieur d'un autre
        List<DemandeDon> demandes = List.of(demandeOuverte(1L, 4L), demandeOuverte(2L, 4L));
        when(reponseRepository.findByDonneurId(5L)).thenReturn(List.of());
        when(demandeRepository.findAll()).thenReturn(demandes);
        when(centreClient.ficheDuCentre(4L)).thenReturn(Optional.of(
                new CentreClient.Fiche(1L, "Centre Test", "Avenue Fictive 1", 31.6295, -7.9811, null)));

        mvc.perform(get("/api/requests").header("Authorization", token(CLE, "5", "DONNEUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].centreId").value(4))
                .andExpect(jsonPath("$[0].centre.id").value(1))
                .andExpect(jsonPath("$[0].centre.nom").value("Centre Test"))
                .andExpect(jsonPath("$[0].centre.adresse").value("Avenue Fictive 1"))
                .andExpect(jsonPath("$[1].centre.nom").value("Centre Test"));
        // Deux demandes du meme centre : un seul appel au center-service
        verify(centreClient, times(1)).ficheDuCentre(4L);
    }

    @Test
    void sansCenterServiceLAlerteResteVisibleSansFicheCentre() throws Exception {
        List<DemandeDon> demandes = List.of(demandeOuverte(1L, 4L));
        when(reponseRepository.findByDonneurId(5L)).thenReturn(List.of());
        when(demandeRepository.findAll()).thenReturn(demandes);
        when(centreClient.ficheDuCentre(4L)).thenReturn(Optional.empty());

        mvc.perform(get("/api/requests").header("Authorization", token(CLE, "5", "DONNEUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].centre").doesNotExist());
    }
}
