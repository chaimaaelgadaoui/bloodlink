package com.bloodlink.center.service;

import java.util.List;
import java.util.Optional;

import com.bloodlink.center.dto.StockListeResponse;
import com.bloodlink.center.dto.StockRequest;
import com.bloodlink.center.dto.StockResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;
import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.StockSangRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StockServiceTest {

    private CentreRepository centreRepository;
    private StockSangRepository stockRepository;
    private StockService service;
    private Centre centre;

    @BeforeEach
    void init() {
        centreRepository = mock(CentreRepository.class);
        stockRepository = mock(StockSangRepository.class);
        // vrai CentreService : seules ses methodes de verification d'identite sont utilisees
        service = new StockService(new CentreService(centreRepository), centreRepository, stockRepository);
        centre = new Centre();
        centre.setId(10L);
        centre.setUtilisateurId(5L);
    }

    private StockSang stock(GroupeSanguin g, int quantite, int seuil) {
        StockSang s = new StockSang();
        s.setCentre(centre);
        s.setGroupeSanguin(g);
        s.setQuantitePoches(quantite);
        s.setSeuilAlerte(seuil);
        return s;
    }

    private void assertStatut(Runnable action, HttpStatus attendu) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(attendu));
    }

    @Test
    void enAlerte_seulementSiQuantiteStrictementSousLeSeuil() {
        assertThat(StockResponse.from(stock(GroupeSanguin.O_NEGATIF, 4, 5)).enAlerte()).isTrue();
        assertThat(StockResponse.from(stock(GroupeSanguin.O_NEGATIF, 5, 5)).enAlerte()).isFalse();
        assertThat(StockResponse.from(stock(GroupeSanguin.O_NEGATIF, 6, 5)).enAlerte()).isFalse();
        assertThat(StockResponse.from(stock(GroupeSanguin.O_NEGATIF, 0, 0)).enAlerte()).isFalse();
        assertThat(StockResponse.from(stock(GroupeSanguin.O_NEGATIF, 0, 1)).enAlerte()).isTrue();
    }

    @Test
    void definir_sansStockExistant_cree() {
        when(centreRepository.findByUtilisateurId(5L)).thenReturn(Optional.of(centre));
        when(stockRepository.findByCentreIdAndGroupeSanguin(10L, GroupeSanguin.A_POSITIF)).thenReturn(Optional.empty());
        when(stockRepository.saveAndFlush(any(StockSang.class))).thenAnswer(i -> i.getArgument(0));

        StockService.Resultat r = service.definir("5", "CENTRE", GroupeSanguin.A_POSITIF, new StockRequest(3, 8));

        assertThat(r.cree()).isTrue();
        assertThat(r.stock().enAlerte()).isTrue();
        ArgumentCaptor<StockSang> captor = ArgumentCaptor.forClass(StockSang.class);
        verify(stockRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getCentre()).isSameAs(centre);
        assertThat(captor.getValue().getGroupeSanguin()).isEqualTo(GroupeSanguin.A_POSITIF);
        assertThat(captor.getValue().getDateMAJ()).isNotNull();
    }

    @Test
    void definir_avecStockExistant_remplaceQuantiteEtSeuil() {
        StockSang existant = stock(GroupeSanguin.A_POSITIF, 3, 8);
        when(centreRepository.findByUtilisateurId(5L)).thenReturn(Optional.of(centre));
        when(stockRepository.findByCentreIdAndGroupeSanguin(10L, GroupeSanguin.A_POSITIF)).thenReturn(Optional.of(existant));
        when(stockRepository.saveAndFlush(existant)).thenReturn(existant);

        StockService.Resultat r = service.definir("5", "CENTRE", GroupeSanguin.A_POSITIF, new StockRequest(20, 8));

        assertThat(r.cree()).isFalse();
        assertThat(existant.getQuantitePoches()).isEqualTo(20);
        assertThat(r.stock().enAlerte()).isFalse();
    }

    @Test
    void mesAlertes_neRenvoieQueLesGroupesSousLeSeuil_etListeTriee() {
        when(centreRepository.findByUtilisateurId(5L)).thenReturn(Optional.of(centre));
        when(stockRepository.findByCentreId(10L)).thenReturn(List.of(
                stock(GroupeSanguin.O_NEGATIF, 1, 5),
                stock(GroupeSanguin.A_POSITIF, 50, 5),
                stock(GroupeSanguin.B_POSITIF, 2, 5)));

        List<StockResponse> alertes = service.mesAlertes("5", "CENTRE");
        StockListeResponse tous = service.mesStocks("5", "CENTRE");

        assertThat(alertes).extracting(StockResponse::groupeSanguin)
                .containsExactly(GroupeSanguin.B_POSITIF, GroupeSanguin.O_NEGATIF);
        assertThat(tous.nombreGroupesEnAlerte()).isEqualTo(2);
        assertThat(tous.stocks()).extracting(StockResponse::groupeSanguin)
                .containsExactly(GroupeSanguin.A_POSITIF, GroupeSanguin.B_POSITIF, GroupeSanguin.O_NEGATIF);
    }

    @Test
    void sansFicheCentre_404() {
        when(centreRepository.findByUtilisateurId(5L)).thenReturn(Optional.empty());
        assertStatut(() -> service.mesStocks("5", "CENTRE"), HttpStatus.NOT_FOUND);
        assertStatut(() -> service.definir("5", "CENTRE", GroupeSanguin.A_POSITIF, new StockRequest(1, 1)),
                HttpStatus.NOT_FOUND);
    }

    @Test
    void groupeNonSaisi_404() {
        when(centreRepository.findByUtilisateurId(5L)).thenReturn(Optional.of(centre));
        when(stockRepository.findByCentreIdAndGroupeSanguin(10L, GroupeSanguin.AB_NEGATIF)).thenReturn(Optional.empty());
        assertStatut(() -> service.monStock("5", "CENTRE", GroupeSanguin.AB_NEGATIF), HttpStatus.NOT_FOUND);
    }

    @Test
    void identiteInvalide_401_et_mauvaisRole_403() {
        assertStatut(() -> service.mesStocks(null, "CENTRE"), HttpStatus.UNAUTHORIZED);
        assertStatut(() -> service.mesStocks("x", "CENTRE"), HttpStatus.UNAUTHORIZED);
        assertStatut(() -> service.mesAlertes("5", "DONNEUR"), HttpStatus.FORBIDDEN);
        assertStatut(() -> service.definir("5", "ADMIN", GroupeSanguin.A_POSITIF, new StockRequest(1, 1)),
                HttpStatus.FORBIDDEN);
    }
}
