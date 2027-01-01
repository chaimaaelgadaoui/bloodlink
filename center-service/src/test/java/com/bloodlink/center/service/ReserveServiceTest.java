package com.bloodlink.center.service;

import java.util.List;

import com.bloodlink.center.dto.ReserveCentreResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.StockSangRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReserveServiceTest {

    private final CentreRepository centreRepository = mock(CentreRepository.class);
    private final StockSangRepository stockRepository = mock(StockSangRepository.class);
    private final ReserveService service = new ReserveService(centreRepository, stockRepository);

    private static Centre centre(long id, String nom) {
        Centre c = new Centre();
        c.setId(id);
        c.setNom(nom);
        return c;
    }

    private static StockSang stock(Centre c, GroupeSanguin g, int quantite, int seuil) {
        StockSang s = new StockSang();
        s.setCentre(c);
        s.setGroupeSanguin(g);
        s.setQuantitePoches(quantite);
        s.setSeuilAlerte(seuil);
        return s;
    }

    @Test
    void chaqueCentreExposeLesHuitGroupes_zeroSiJamaisSaisi() {
        Centre a = centre(1L, "Centre A");
        Centre b = centre(2L, "centre B");
        when(centreRepository.findAll()).thenReturn(List.of(b, a));
        when(stockRepository.findAll()).thenReturn(List.of(stock(a, GroupeSanguin.O_NEGATIF, 7, 5)));

        List<ReserveCentreResponse> reserves = service.reservesPubliques();

        assertThat(reserves).extracting(r -> r.centre().nom()).containsExactly("Centre A", "centre B");
        assertThat(reserves.get(0).stock()).hasSize(8);
        assertThat(reserves.get(0).stock().stream()
                .filter(g -> g.groupeSanguin() == GroupeSanguin.O_NEGATIF).findFirst().orElseThrow().quantitePoches())
                .isEqualTo(7);
        assertThat(reserves.get(1).stock()).allSatisfy(g -> assertThat(g.quantitePoches()).isZero());
    }

    @Test
    void centreDesactiveParLAdministrateur_nApparaitPas() {
        Centre actif = centre(1L, "Centre A");
        Centre desactive = centre(2L, "Centre B");
        desactive.setActif(false);
        when(centreRepository.findAll()).thenReturn(List.of(actif, desactive));
        when(stockRepository.findAll()).thenReturn(List.of(stock(desactive, GroupeSanguin.O_NEGATIF, 4, 5)));

        assertThat(service.reservesPubliques()).extracting(r -> r.centre().nom()).containsExactly("Centre A");
    }
}
