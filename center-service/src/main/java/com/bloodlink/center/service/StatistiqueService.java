package com.bloodlink.center.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import com.bloodlink.center.dto.DonMensuelResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.entity.DonComptabilise;
import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.DonComptabiliseRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Statistiques du centre connecte : dons comptabilises par mois sur les 6 derniers mois (mois en cours inclus). */
@Service
public class StatistiqueService {

    public static final int NB_MOIS = 6;
    private static final ZoneId FUSEAU = ZoneId.of("Africa/Casablanca");

    private final CentreService centreService;
    private final CentreRepository centreRepository;
    private final DonComptabiliseRepository donRepository;
    private final Clock horloge;

    @Autowired
    public StatistiqueService(CentreService centreService, CentreRepository centreRepository,
                              DonComptabiliseRepository donRepository) {
        this(centreService, centreRepository, donRepository, Clock.system(FUSEAU));
    }

    StatistiqueService(CentreService centreService, CentreRepository centreRepository,
                       DonComptabiliseRepository donRepository, Clock horloge) {
        this.centreService = centreService;
        this.centreRepository = centreRepository;
        this.donRepository = donRepository;
        this.horloge = horloge;
    }

    /** GET /api/centers/me/stats/dons-mensuels : du plus ancien au mois en cours. */
    @Transactional(readOnly = true)
    public List<DonMensuelResponse> donsMensuels(String userId, String role) {
        Long utilisateurId = centreService.verifierCentre(userId, role);
        Centre centre = centreRepository.findByUtilisateurId(utilisateurId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Aucune fiche centre pour ce compte : creez d'abord la fiche du centre"));
        YearMonth courant = YearMonth.from(LocalDate.now(horloge));
        YearMonth premier = courant.minusMonths(NB_MOIS - 1L);
        Instant depuis = premier.atDay(1).atStartOfDay(FUSEAU).toInstant();
        List<DonComptabilise> dons = donRepository.findByCentreIdAndDateTraitementGreaterThanEqual(centre.getId(), depuis);

        List<DonMensuelResponse> resultat = new ArrayList<>();
        for (int i = 0; i < NB_MOIS; i++) {
            YearMonth mois = premier.plusMonths(i);
            long nombre = dons.stream()
                    .filter(d -> YearMonth.from(d.getDateTraitement().atZone(FUSEAU)).equals(mois))
                    .count();
            resultat.add(new DonMensuelResponse(mois.getMonthValue(), nombre));
        }
        return resultat;
    }
}
