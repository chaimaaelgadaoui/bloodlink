package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.DonneurProcheResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.DonneurRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * Recherche des donneurs autour d'un point [SCRUM-248].
 * La base ne garde que ceux du carre qui entoure le cercle ; la distance exacte (Haversine) est calculee ensuite.
 */
@Service
public class DonneursProchesService {

    private static final double RAYON_TERRE_KM = 6371.0;
    private static final double KM_PAR_DEGRE_LATITUDE = 111.0;

    private final DonneurRepository donneurRepository;

    public DonneursProchesService(DonneurRepository donneurRepository) {
        this.donneurRepository = donneurRepository;
    }

    /**
     * Donneurs a moins de {@code rayonKm} du point, du plus proche au plus eloigne.
     *
     * @param groupeReceveur     si renseigne (O- ou O_NEGATIF), seulement les donneurs compatibles avec ce groupe
     * @param eligiblesSeulement si vrai, seulement les donneurs au statut ELIGIBLE
     */
    @Transactional(readOnly = true)
    @com.bloodlink.donor.audit.AuditAcces(action = "DONNEURS_PROCHES_CONSULTES", type = "PROFIL",
            cible = com.bloodlink.donor.audit.AuditAcces.Cible.DONNEURS_DU_RESULTAT)
    public List<DonneurProcheResponse> trouver(double latitude, double longitude, double rayonKm,
                                               String groupeReceveur, boolean eligiblesSeulement) {
        // Groupe valide avant de lire la base : un groupe inconnu donne 400.
        List<String> compatibles = groupeReceveur == null ? null
                : CompatibiliteSanguine.donneursCompatibles(RechercheDonneurService.nomLong(groupeReceveur));

        double deltaLat = rayonKm / KM_PAR_DEGRE_LATITUDE;
        // Un degre de longitude raccourcit avec la latitude. Garde-fou pres des poles (division par ~0).
        double cosLat = Math.max(Math.cos(Math.toRadians(latitude)), 0.01);
        double deltaLon = rayonKm / (KM_PAR_DEGRE_LATITUDE * cosLat);

        List<Donneur> candidats = donneurRepository.findByLatitudeBetweenAndLongitudeBetween(
                latitude - deltaLat, latitude + deltaLat, longitude - deltaLon, longitude + deltaLon);

        return candidats.stream()
                .filter(d -> !eligiblesSeulement || EligibiliteCalculateur.ELIGIBLE.equals(d.getStatutEligibilite()))
                // Le profil enregistre "O-", d'autres donnees "O_NEGATIF" : on compare les noms longs.
                .filter(d -> compatibles == null || compatibles.contains(RechercheDonneurService.nomLong(d.getGroupeSanguin())))
                .map(d -> new DonneurProcheResponse(d.getId(), d.getUtilisateurId(), d.getNom(), d.getTelephone(), d.getGroupeSanguin(),
                        d.getLatitude(), d.getLongitude(), d.getStatutEligibilite(),
                        arrondi(distanceKm(latitude, longitude, d.getLatitude(), d.getLongitude()))))
                .filter(r -> r.distanceKm() <= rayonKm)
                .sorted(Comparator.comparingDouble(DonneurProcheResponse::distanceKm))
                .toList();
    }

    /** Distance a vol d'oiseau entre deux points GPS, en km (formule de Haversine). */
    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return RAYON_TERRE_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static double arrondi(double km) {
        return Math.round(km * 10.0) / 10.0;
    }
}
