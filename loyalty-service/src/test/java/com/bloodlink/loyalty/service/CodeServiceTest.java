package com.bloodlink.loyalty.service;

import java.util.Optional;

import com.bloodlink.loyalty.dto.CodeResponse;
import com.bloodlink.loyalty.entity.EchangeRecompense;
import com.bloodlink.loyalty.entity.Partenaire;
import com.bloodlink.loyalty.entity.Recompense;
import com.bloodlink.loyalty.entity.StatutEchange;
import com.bloodlink.loyalty.exception.ApiException;
import com.bloodlink.loyalty.repository.EchangeRecompenseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CodeServiceTest {

    private static final String CODE = "BL-ABCD-EFGH-JKMN";

    private EchangeRecompenseRepository echangeRepository;
    private CodeService service;
    private EchangeRecompense echange;

    @BeforeEach
    void init() {
        echangeRepository = mock(EchangeRecompenseRepository.class);
        service = new CodeService(echangeRepository, TransactionOperations.withoutTransaction());
        Partenaire partenaire = new Partenaire();
        partenaire.setNom("Cafe Test");
        Recompense recompense = new Recompense();
        recompense.setId(5L);
        recompense.setNom("Cafe offert");
        recompense.setPartenaire(partenaire);
        echange = new EchangeRecompense();
        echange.setId(1L);
        echange.setDonneurId(17L);
        echange.setRecompense(recompense);
        echange.setCodeUtilisation(CODE);
        echange.setStatut(StatutEchange.UTILISE);
        when(echangeRepository.trouverParCode(CODE)).thenReturn(Optional.of(echange));
    }

    @Test
    void premiereUtilisation_reussit() {
        when(echangeRepository.marquerUtilise(eq(CODE), any())).thenReturn(1);

        CodeResponse r = service.utiliser(CODE);

        assertThat(r.code()).isEqualTo(CODE);
        assertThat(r.statut()).isEqualTo(StatutEchange.UTILISE);
        assertThat(r.recompenseNom()).isEqualTo("Cafe offert");
    }

    @Test
    void codeEnMinusculesEtAvecEspaces_estNormalise() {
        when(echangeRepository.marquerUtilise(eq(CODE), any())).thenReturn(1);

        service.utiliser("  bl-abcd-efgh-jkmn ");

        verify(echangeRepository).marquerUtilise(eq(CODE), any());
    }

    @Test
    void deuxiemeUtilisation_409_codeDejaUtilise() {
        when(echangeRepository.marquerUtilise(eq(CODE), any())).thenReturn(0);

        assertThatThrownBy(() -> service.utiliser(CODE)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(e.getCode()).isEqualTo("CODE_DEJA_UTILISE");
        });
    }

    @Test
    void codeInconnu_404() {
        when(echangeRepository.marquerUtilise(eq("BL-ZZZZ-ZZZZ-ZZZZ"), any())).thenReturn(0);
        when(echangeRepository.trouverParCode("BL-ZZZZ-ZZZZ-ZZZZ")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.utiliser("BL-ZZZZ-ZZZZ-ZZZZ")).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(e.getCode()).isEqualTo("CODE_INCONNU");
        });
        assertThatThrownBy(() -> service.consulter("n'importe quoi")).isInstanceOf(ApiException.class);
    }

    @Test
    void consulter_neModifieRien() {
        CodeResponse r = service.consulter(CODE);

        assertThat(r.code()).isEqualTo(CODE);
        verify(echangeRepository, org.mockito.Mockito.never()).marquerUtilise(any(), any());
    }
}
