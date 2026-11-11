package com.bloodlink.center.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockSangRepository extends JpaRepository<StockSang, Long> {

    /** Les stocks saisis d'un centre [SCRUM-67]. */
    List<StockSang> findByCentreId(Long centreId);

    /** Le stock d'un centre pour un groupe : unique (centre, groupe) [SCRUM-67]. */
    Optional<StockSang> findByCentreIdAndGroupeSanguin(Long centreId, GroupeSanguin groupeSanguin);

    /**
     * Ajoute des poches au stock d'un groupe en UNE instruction atomique [SCRUM-80] : cree la ligne
     * (seuil d'alerte 0) si elle n'existe pas, sinon incremente la quantite sans toucher au seuil.
     * Pas de lecture puis ecriture en Java : deux dons simultanes ne peuvent pas s'ecraser
     * (PostgreSQL verrouille la ligne le temps de la mise a jour). Specifique a PostgreSQL (ON CONFLICT).
     */
    @Modifying
    @Query(value = """
            INSERT INTO stock_sang (centre_id, groupe_sanguin, quantite_poches, seuil_alerte, datemaj)
            VALUES (:centreId, :groupe, :quantite, 0, :maintenant)
            ON CONFLICT (centre_id, groupe_sanguin) DO UPDATE
            SET quantite_poches = stock_sang.quantite_poches + EXCLUDED.quantite_poches,
                datemaj = EXCLUDED.datemaj
            """, nativeQuery = true)
    void ajouterPoches(@Param("centreId") Long centreId, @Param("groupe") String groupe,
                       @Param("quantite") int quantite, @Param("maintenant") Instant maintenant);
}
