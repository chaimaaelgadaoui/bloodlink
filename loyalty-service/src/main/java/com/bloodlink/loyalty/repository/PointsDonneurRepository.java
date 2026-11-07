package com.bloodlink.loyalty.repository;

import java.util.Optional;

import com.bloodlink.loyalty.entity.PointsDonneur;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PointsDonneurRepository extends JpaRepository<PointsDonneur, Long> {

    Optional<PointsDonneur> findByDonneurId(Long donneurId);

    /** Lecture avec verrou (SELECT ... FOR UPDATE) : deux dons du meme donneur se traitent l'un apres l'autre [SCRUM-81]. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PointsDonneur p where p.donneurId = :donneurId")
    Optional<PointsDonneur> findByDonneurIdForUpdate(@Param("donneurId") Long donneurId);

    /**
     * Cree la ligne du donneur (0 point, BRONZE) si elle n'existe pas encore, sans erreur en cas de creation
     * simultanee [SCRUM-81]. Specifique a PostgreSQL (ON CONFLICT).
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO points_donneur (donneur_id, points_actuels, points_cumules, niveau, nombre_dons_total)
            VALUES (:donneurId, 0, 0, 'BRONZE', 0)
            ON CONFLICT (donneur_id) DO NOTHING
            """, nativeQuery = true)
    void creerSiAbsent(@Param("donneurId") Long donneurId);
}
