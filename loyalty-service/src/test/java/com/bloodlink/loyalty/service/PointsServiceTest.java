package com.bloodlink.loyalty.service;

import java.time.LocalDateTime;
import java.util.Optional;

import com.bloodlink.loyalty.config.LoyaltyProperties;
import com.bloodlink.loyalty.config.NiveauCalculateur;
import com.bloodlink.loyalty.entity.DonCredite;
import com.bloodlink.loyalty.entity.NiveauFidelite;
import com.bloodlink.loyalty.entity.PointsDonneur;
import com.bloodlink.loyalty.event.DonValideEvent;
import com.bloodlink.loyalty.repository.DonCrediteRepository;
import com.bloodlink.loyalty.repository.EvenementSortantRepository;
import com.bloodlink.loyalty.entity.EvenementSortant;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.bloodlink.loyalty.repository.PointsDonneurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PointsServiceTest {

    private PointsDonneurRepository pointsRepository;
    private DonCrediteRepository donRepository;
    private EvenementSortantRepository outboxRepository;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private PointsService service;

    @BeforeEach
    void init() {
        pointsRepository = mock(PointsDonneurRepository.class);
        donRepository = mock(DonCrediteRepository.class);
        outboxRepository = mock(EvenementSortantRepository.class);
        LoyaltyProperties props = new LoyaltyProperties(100, new LoyaltyProperties.Niveaux(500, 1500));
        service = new PointsService(pointsRepository, donRepository, new NiveauCalculateur(props), props,
                TransactionOperations.withoutTransaction(), outboxRepository, jsonMapper);
        when(pointsRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    private DonValideEvent evenement(Long donId, Long donneurId) {
        return new DonValideEvent("evt-" + donId, donId, 42L, donneurId, 3L, "O_NEGATIF", 1, LocalDateTime.now());
    }

    private PointsDonneur ligne(int actuels, int cumules, int dons, NiveauFidelite niveau) {
        PointsDonneur p = new PointsDonneur();
        p.setDonneurId(17L);
        p.setPointsActuels(actuels);
        p.setPointsCumules(cumules);
        p.setNombreDonsTotal(dons);
        p.setNiveau(niveau);
        return p;
    }

    @Test
    void premierDon_creeLaLigne_100Points_Bronze() {
        when(pointsRepository.findByDonneurIdForUpdate(17L)).thenReturn(Optional.of(ligne(0, 0, 0, NiveauFidelite.BRONZE)));

        assertThat(service.traiter(evenement(108L, 17L))).isTrue();

        verify(pointsRepository).creerSiAbsent(17L);
        ArgumentCaptor<PointsDonneur> p = ArgumentCaptor.forClass(PointsDonneur.class);
        verify(pointsRepository).saveAndFlush(p.capture());
        assertThat(p.getValue().getPointsActuels()).isEqualTo(100);
        assertThat(p.getValue().getPointsCumules()).isEqualTo(100);
        assertThat(p.getValue().getNombreDonsTotal()).isEqualTo(1);
        assertThat(p.getValue().getNiveau()).isEqualTo(NiveauFidelite.BRONZE);
        ArgumentCaptor<DonCredite> trace = ArgumentCaptor.forClass(DonCredite.class);
        verify(donRepository).saveAndFlush(trace.capture());
        assertThat(trace.getValue().getDonId()).isEqualTo(108L);
        assertThat(trace.getValue().getEventId()).isEqualTo("evt-108");
        assertThat(trace.getValue().getDonneurId()).isEqualTo(17L);
        assertThat(trace.getValue().getPoints()).isEqualTo(100);
    }

    @Test
    void cinquiemeDon_atteintExactementLeSeuilArgent() {
        PointsDonneur p = ligne(400, 400, 4, NiveauFidelite.BRONZE);
        when(pointsRepository.findByDonneurIdForUpdate(17L)).thenReturn(Optional.of(p));

        service.traiter(evenement(109L, 17L));

        assertThat(p.getPointsCumules()).isEqualTo(500);
        assertThat(p.getNiveau()).isEqualTo(NiveauFidelite.ARGENT);
    }

    @Test
    void quatriemeDon_resteBronze_499Impossible_400Bronze() {
        PointsDonneur p = ligne(300, 300, 3, NiveauFidelite.BRONZE);
        when(pointsRepository.findByDonneurIdForUpdate(17L)).thenReturn(Optional.of(p));

        service.traiter(evenement(110L, 17L));

        assertThat(p.getPointsCumules()).isEqualTo(400);
        assertThat(p.getNiveau()).isEqualTo(NiveauFidelite.BRONZE);
    }

    @Test
    void quinziemeDon_atteintExactementLeSeuilOr() {
        PointsDonneur p = ligne(1400, 1400, 14, NiveauFidelite.ARGENT);
        when(pointsRepository.findByDonneurIdForUpdate(17L)).thenReturn(Optional.of(p));

        service.traiter(evenement(111L, 17L));

        assertThat(p.getPointsCumules()).isEqualTo(1500);
        assertThat(p.getNiveau()).isEqualTo(NiveauFidelite.OR);
        assertThat(p.getNombreDonsTotal()).isEqualTo(15);
    }

    @Test
    void soldeDepense_neFaitPasBaisserLeNiveau() {
        // 1500 points gagnes, 1450 depenses (solde 50) : le niveau reste OR, calcule sur les points cumules
        PointsDonneur p = ligne(50, 1500, 15, NiveauFidelite.OR);
        when(pointsRepository.findByDonneurIdForUpdate(17L)).thenReturn(Optional.of(p));

        service.traiter(evenement(112L, 17L));

        assertThat(p.getPointsActuels()).isEqualTo(150);
        assertThat(p.getPointsCumules()).isEqualTo(1600);
        assertThat(p.getNiveau()).isEqualTo(NiveauFidelite.OR);
    }

    @Test
    void donDejaCredite_neCreditePasDeuxFois() {
        when(donRepository.existsByDonId(108L)).thenReturn(true);

        assertThat(service.traiter(evenement(108L, 17L))).isFalse();

        verify(pointsRepository, never()).creerSiAbsent(any());
        verify(pointsRepository, never()).saveAndFlush(any());
        verify(donRepository, never()).saveAndFlush(any());
    }

    @Test
    void traitementSimultane_uniciteViolee_estIgnoreSiLeDonEstDejaTrace() {
        when(donRepository.existsByDonId(108L)).thenReturn(false, true);
        when(donRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("doublon"));

        assertThat(service.traiter(evenement(108L, 17L))).isFalse();
    }

    @Test
    void erreurDeBaseSansDonTrace_estRelanceePourQueKafkaReessaie() {
        when(donRepository.existsByDonId(108L)).thenReturn(false, false);
        when(donRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("autre erreur"));

        assertThatThrownBy(() -> service.traiter(evenement(108L, 17L))).isInstanceOf(DataIntegrityViolationException.class);
    }

    private JsonNode evenementPublie() {
        ArgumentCaptor<EvenementSortant> captor = ArgumentCaptor.forClass(EvenementSortant.class);
        verify(outboxRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getTopic()).isEqualTo("points-credites");
        assertThat(captor.getValue().getPublieLe()).isNull();                      // en attente de publication
        return jsonMapper.readTree(captor.getValue().getPayload());
    }

    @Test
    void creditEcritLEvenementPointsCreditesDansLaBoiteDEnvoi_sansDonneesPersonnelles() {
        when(pointsRepository.findByDonneurIdForUpdate(17L)).thenReturn(Optional.of(ligne(0, 0, 0, NiveauFidelite.BRONZE)));

        service.traiter(evenement(108L, 17L));

        ArgumentCaptor<EvenementSortant> captor = ArgumentCaptor.forClass(EvenementSortant.class);
        verify(outboxRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getCle()).isEqualTo("17");                    // cle Kafka = donneurId
        JsonNode json = jsonMapper.readTree(captor.getValue().getPayload());
        assertThat(json.get("eventId").asText()).isNotBlank();
        assertThat(json.get("donId").asLong()).isEqualTo(108L);
        assertThat(json.get("demandeId").asLong()).isEqualTo(42L);
        assertThat(json.get("donneurId").asLong()).isEqualTo(17L);
        assertThat(json.get("pointsGagnes").asInt()).isEqualTo(100);
        assertThat(json.get("pointsActuels").asInt()).isEqualTo(100);
        assertThat(json.get("pointsCumules").asInt()).isEqualTo(100);
        assertThat(json.get("niveau").asText()).isEqualTo("BRONZE");
        assertThat(json.get("niveauPrecedent").asText()).isEqualTo("BRONZE");
        assertThat(json.get("niveauChange").asBoolean()).isFalse();
        assertThat(json.get("dateCredit").asText()).matches("\\d{4}-\\d{2}-\\d{2}T.*");   // ISO-8601
        assertThat(json.has("nom")).isFalse();
        assertThat(json.has("email")).isFalse();
    }

    @Test
    void cinquiemeDon_publieNiveauChangeAvecLAncienEtLeNouveauNiveau() {
        when(pointsRepository.findByDonneurIdForUpdate(17L)).thenReturn(Optional.of(ligne(400, 400, 4, NiveauFidelite.BRONZE)));

        service.traiter(evenement(109L, 17L));

        JsonNode json = evenementPublie();
        assertThat(json.get("niveau").asText()).isEqualTo("ARGENT");
        assertThat(json.get("niveauPrecedent").asText()).isEqualTo("BRONZE");
        assertThat(json.get("niveauChange").asBoolean()).isTrue();
        assertThat(json.get("pointsActuels").asInt()).isEqualTo(500);
    }

    @Test
    void donDejaCredite_neCreeAucunEvenement() {
        when(donRepository.existsByDonId(108L)).thenReturn(true);

        service.traiter(evenement(108L, 17L));

        verify(outboxRepository, never()).saveAndFlush(any());
    }

    @Test
    void evenementInvalide_estIgnore() {
        assertThat(service.traiter(null)).isFalse();
        assertThat(service.traiter(evenement(null, 17L))).isFalse();
        assertThat(service.traiter(evenement(108L, null))).isFalse();

        verify(pointsRepository, never()).creerSiAbsent(any());
    }
}
