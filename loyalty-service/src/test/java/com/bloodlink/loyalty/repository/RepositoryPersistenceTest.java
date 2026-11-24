package com.bloodlink.loyalty.repository;

import com.bloodlink.loyalty.entity.EchangeRecompense;
import com.bloodlink.loyalty.entity.Partenaire;
import com.bloodlink.loyalty.entity.NiveauFidelite;
import com.bloodlink.loyalty.entity.StatutEchange;
import com.bloodlink.loyalty.entity.PointsDonneur;
import com.bloodlink.loyalty.entity.Recompense;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Mapping JPA et repositories des 4 entités (H2, annulé après chaque test). */
@SpringBootTest
@Transactional
class RepositoryPersistenceTest {

    @Autowired private PointsDonneurRepository pointsRepository;
    @Autowired private PartenaireRepository partenaireRepository;
    @Autowired private RecompenseRepository recompenseRepository;
    @Autowired private EchangeRecompenseRepository echangeRepository;
    @Autowired private EntityManager em;

    private Partenaire nouveauPartenaire(String nom) {
        Partenaire p = new Partenaire();
        p.setNom(nom);
        p.setType("PHARMACIE");
        p.setAdresse("12 rue des Donneurs, Marrakech");
        return partenaireRepository.saveAndFlush(p);
    }

    private Recompense nouvelleRecompense(Partenaire partenaire, String nom) {
        Recompense r = new Recompense();
        r.setNom(nom);
        r.setDescription("Bon d'achat");
        r.setCoutPoints(100);
        r.setType("BON");
        r.setStockDisponible(10);
        r.setPartenaire(partenaire);
        return recompenseRepository.saveAndFlush(r);
    }

    @Test
    void pointsDonneur_enregistreEtRelit() {
        PointsDonneur p = new PointsDonneur();
        p.setDonneurId(17L);
        p.setPointsActuels(250);
        p.setNiveau(NiveauFidelite.ARGENT);
        p.setPointsCumules(500);
        p.setNombreDonsTotal(5);
        PointsDonneur saved = pointsRepository.saveAndFlush(p);
        em.clear();

        assertNotNull(saved.getId());
        PointsDonneur found = pointsRepository.findByDonneurId(17L).orElseThrow();
        assertEquals(250, found.getPointsActuels());
        assertEquals(NiveauFidelite.ARGENT, found.getNiveau());
        assertEquals(500, found.getPointsCumules());
        assertEquals(5, found.getNombreDonsTotal());
    }

    @Test
    void pointsDonneur_donneurIdEstUnique() {
        PointsDonneur a = new PointsDonneur();
        a.setDonneurId(99L);
        pointsRepository.saveAndFlush(a);

        PointsDonneur b = new PointsDonneur();
        b.setDonneurId(99L);
        assertThrows(DataIntegrityViolationException.class, () -> pointsRepository.saveAndFlush(b));
    }

    @Test
    void partenaire_enregistreEtRelit() {
        Partenaire saved = nouveauPartenaire("Pharmacie Centrale");
        em.clear();

        Partenaire found = partenaireRepository.findById(saved.getId()).orElseThrow();
        assertEquals("Pharmacie Centrale", found.getNom());
        assertEquals("PHARMACIE", found.getType());
        assertEquals("12 rue des Donneurs, Marrakech", found.getAdresse());
    }

    @Test
    void recompense_appartientAUnPartenaire_etUnPartenairePeutEnProposerPlusieurs() {
        Partenaire partenaire = nouveauPartenaire("Cafe Atlas");
        Recompense r1 = nouvelleRecompense(partenaire, "Cafe offert");
        nouvelleRecompense(partenaire, "Gateau offert");
        em.clear();

        Recompense found = recompenseRepository.findById(r1.getId()).orElseThrow();
        assertEquals("Cafe offert", found.getNom());
        assertEquals(100, found.getCoutPoints());
        assertEquals(10, found.getStockDisponible());
        assertEquals(partenaire.getId(), found.getPartenaire().getId());
        assertEquals(2, recompenseRepository.findByPartenaireId(partenaire.getId()).size());
    }

    @Test
    void recompense_sansPartenaireEstRefusee() {
        Recompense r = new Recompense();
        r.setNom("Orpheline");
        assertThrows(Exception.class, () -> recompenseRepository.saveAndFlush(r));
    }

    @Test
    void echangeRecompense_estAssocieAUneRecompense_etDonneurIdSansCleEtrangere() {
        Recompense recompense = nouvelleRecompense(nouveauPartenaire("Librairie"), "Livre");

        EchangeRecompense e = new EchangeRecompense();
        e.setDonneurId(4242L); // aucun donneur n'existe dans cette base : pas de clé étrangère
        e.setRecompense(recompense);
        e.setDateEchange(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        e.setStatut(StatutEchange.GENERE);
        e.setCodeUtilisation("BL-ABCD-EFGH-JKMN");
        e.setPointsDepenses(300);
        EchangeRecompense saved = echangeRepository.saveAndFlush(e);
        em.clear();

        EchangeRecompense found = echangeRepository.findById(saved.getId()).orElseThrow();
        assertEquals(4242L, found.getDonneurId());
        assertEquals(recompense.getId(), found.getRecompense().getId());
        assertEquals(StatutEchange.GENERE, found.getStatut());
        assertEquals("BL-ABCD-EFGH-JKMN", found.getCodeUtilisation());
        assertEquals(300, found.getPointsDepenses());
        assertNotNull(found.getDateEchange());
        assertTrue(echangeRepository.findByDonneurId(4242L).size() == 1);
    }

    @Test
    void echangeRecompense_sansRecompenseEstRefuse() {
        EchangeRecompense e = new EchangeRecompense();
        e.setDonneurId(1L);
        assertThrows(Exception.class, () -> echangeRepository.saveAndFlush(e));
    }
}
