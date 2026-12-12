package com.bloodlink.center.service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import com.bloodlink.center.dto.DonMensuelResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.entity.DonComptabilise;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.DonComptabiliseRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StatistiqueServiceTest {

    private final CentreService centreService = mock(CentreService.class);
    private final CentreRepository centreRepository = mock(CentreRepository.class);
    private final DonComptabiliseRepository donRepository = mock(DonComptabiliseRepository.class);
    private final Clock horloge = Clock.fixed(Instant.parse("2026-12-09T12:00:00Z"), ZoneId.of("Africa/Casablanca"));
    private final StatistiqueService service =
            new StatistiqueService(centreService, centreRepository, donRepository, horloge);

    private static DonComptabilise don(String instant) {
        DonComptabilise d = new DonComptabilise();
        d.setDateTraitement(Instant.parse(instant));
        return d;
    }

    @Test
    void sixMoisDuPlusAncienAuMoisEnCours_avecLeNombreDeDons() {
        Centre centre = new Centre();
        centre.setId(30L);
        when(centreService.verifierCentre("3", "CENTRE")).thenReturn(3L);
        when(centreRepository.findByUtilisateurId(3L)).thenReturn(Optional.of(centre));
        when(donRepository.findByCentreIdAndDateTraitementGreaterThanEqual(eq(30L), any())).thenReturn(List.of(
                don("2026-12-02T10:00:00Z"), don("2026-12-05T10:00:00Z"), don("2026-10-20T10:00:00Z")));

        List<DonMensuelResponse> mois = service.donsMensuels("3", "CENTRE");

        assertThat(mois).extracting(DonMensuelResponse::month).containsExactly(7, 8, 9, 10, 11, 12);
        assertThat(mois).extracting(DonMensuelResponse::dons).containsExactly(0L, 0L, 0L, 1L, 0L, 2L);
    }
}
