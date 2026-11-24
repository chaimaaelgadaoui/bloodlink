package com.bloodlink.loyalty.service;

import java.util.Optional;

import com.bloodlink.loyalty.dto.EchangeEffectueResponse;
import com.bloodlink.loyalty.entity.EchangeRecompense;
import com.bloodlink.loyalty.entity.NiveauFidelite;
import com.bloodlink.loyalty.entity.Partenaire;
import com.bloodlink.loyalty.entity.PointsDonneur;
import com.bloodlink.loyalty.entity.Recompense;
import com.bloodlink.loyalty.entity.StatutEchange;
import com.bloodlink.loyalty.exception.ApiException;
import com.bloodlink.loyalty.repository.EchangeRecompenseRepository;
import com.bloodlink.loyalty.repository.PointsDonneurRepository;
import com.bloodlink.loyalty.repository.RecompenseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EchangeServiceTest {

    private PointsDonneurRepository pointsRepository;
    private RecompenseRepository recompenseRepository;
    private EchangeRecompenseRepository echangeRepository;
    private EchangeService service;
    private Recompense recompense;
    private PointsDonneur points;

    @BeforeEach
    void init() {
        pointsRepository = mock(PointsDonneurRepository.class);
        recompenseRepository = mock(RecompenseRepository.class);
        echangeRepository = mock(EchangeRecompenseRepository.class);
        service = new EchangeService(pointsRepository, recompenseRepository, echangeRepository, new CodeGenerator(),
                TransactionOperations.withoutTransaction());

        Partenaire partenaire = new Partenaire();
        partenaire.setId(1L);
        partenaire.setNom("Cafe Test");
        recompense = new Recompense();
        recompense.setId(5L);
        recompense.setNom("Cafe offert");
        recompense.setCoutPoints(300);
        recompense.setStockDisponible(3);
        recompense.setPartenaire(partenaire);
        points = new PointsDonneur();
        points.setDonneurId(17L);
        points.setPointsActuels(500);
        points.setPointsCumules(500);
        points.setNiveau(NiveauFidelite.ARGENT);
        points.setNombreDonsTotal(5);

        when(recompenseRepository.existsById(5L)).thenReturn(true);
        when(recompenseRepository.trouverPourMiseAJour(5L)).thenReturn(Optional.of(recompense));
        when(pointsRepository.findByDonneurIdForUpdate(17L)).thenReturn(Optional.of(points));
        when(echangeRepository.saveAndFlush(any())).thenAnswer(i -> {
            EchangeRecompense e = i.getArgument(0);
            e.setId(99L);
            return e;
        });
    }

    private void assertApi(Runnable action, HttpStatus statut, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(statut);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }

    @Test
    void echange_retireLesPointsActuelsSeulement_baisseLeStock_etGenereUnCode() {
        EchangeEffectueResponse r = service.echanger(17L, 5L);

        assertThat(points.getPointsActuels()).isEqualTo(200);
        assertThat(points.getPointsCumules()).isEqualTo(500);                 // jamais touche
        assertThat(points.getNiveau()).isEqualTo(NiveauFidelite.ARGENT);     // le niveau ne baisse pas
        assertThat(recompense.getStockDisponible()).isEqualTo(2);
        assertThat(r.pointsRestants()).isEqualTo(200);
        ArgumentCaptor<EchangeRecompense> captor = ArgumentCaptor.forClass(EchangeRecompense.class);
        verify(echangeRepository).saveAndFlush(captor.capture());
        EchangeRecompense e = captor.getValue();
        assertThat(e.getDonneurId()).isEqualTo(17L);
        assertThat(e.getStatut()).isEqualTo(StatutEchange.GENERE);
        assertThat(e.getPointsDepenses()).isEqualTo(300);
        assertThat(e.getDateEchange()).isNotNull();
        assertThat(e.getDateUtilisation()).isNull();
        assertThat(CodeGenerator.estValide(e.getCodeUtilisation())).isTrue();
        assertThat(r.echange().code()).isEqualTo(e.getCodeUtilisation());
    }

    @Test
    void soldeEgalAuCout_estAccepte_etLaisseZero() {
        points.setPointsActuels(300);

        service.echanger(17L, 5L);

        assertThat(points.getPointsActuels()).isZero();
    }

    @Test
    void soldeInsuffisant_409_rienNestModifie() {
        points.setPointsActuels(299);

        assertApi(() -> service.echanger(17L, 5L), HttpStatus.CONFLICT, "SOLDE_INSUFFISANT");

        assertThat(points.getPointsActuels()).isEqualTo(299);
        assertThat(recompense.getStockDisponible()).isEqualTo(3);
        verify(echangeRepository, never()).saveAndFlush(any());
    }

    @Test
    void donneurSansLigneDePoints_409_soldeInsuffisant() {
        when(pointsRepository.findByDonneurIdForUpdate(18L)).thenReturn(Optional.empty());

        assertApi(() -> service.echanger(18L, 5L), HttpStatus.CONFLICT, "SOLDE_INSUFFISANT");

        assertThat(recompense.getStockDisponible()).isEqualTo(3);
        verify(echangeRepository, never()).saveAndFlush(any());
    }

    @Test
    void stockEpuise_409_rienNestModifie() {
        recompense.setStockDisponible(0);

        assertApi(() -> service.echanger(17L, 5L), HttpStatus.CONFLICT, "STOCK_EPUISE");

        assertThat(points.getPointsActuels()).isEqualTo(500);
        assertThat(recompense.getStockDisponible()).isZero();
        verify(echangeRepository, never()).saveAndFlush(any());
    }

    @Test
    void recompenseInconnue_404_sansPrendreDeVerrou() {
        when(recompenseRepository.existsById(999L)).thenReturn(false);

        assertApi(() -> service.echanger(17L, 999L), HttpStatus.NOT_FOUND, "RECOMPENSE_INCONNUE");

        verify(pointsRepository, never()).findByDonneurIdForUpdate(anyLong());
    }

    @Test
    void collisionDeCode_unNouveauCodeEstTire() {
        when(echangeRepository.existsByCodeUtilisation(any())).thenReturn(true, true, false);

        service.echanger(17L, 5L);

        verify(echangeRepository).saveAndFlush(any());
    }

    @Test
    void mesPoints_donneurSansLigne_renvoieZeroBronze() {
        when(pointsRepository.findByDonneurId(18L)).thenReturn(Optional.empty());

        var vide = service.mesPoints(18L);

        assertThat(vide.pointsActuels()).isZero();
        assertThat(vide.pointsCumules()).isZero();
        assertThat(vide.niveau()).isEqualTo(NiveauFidelite.BRONZE);
    }
}
