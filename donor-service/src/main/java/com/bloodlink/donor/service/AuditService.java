package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.AuditAccesResponse;
import com.bloodlink.donor.dto.AuditPageResponse;
import com.bloodlink.donor.entity.AuditAccesDonneur;
import com.bloodlink.donor.exception.AccesRefuseException;
import com.bloodlink.donor.exception.NonAuthentifieException;
import com.bloodlink.donor.repository.AuditAccesRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Journal d'audit des acces aux donnees des donneurs [SCRUM-109] :
 * ecriture (appelee par l'aspect) et consultation reservee a l'administrateur.
 */
@Service
public class AuditService {

    public static final String ROLE_ADMIN = "ADMIN";
    /** Role note quand l'appel vient d'un autre service (aucun utilisateur derriere). */
    public static final String ROLE_SERVICE = "SERVICE";
    public static final String AUTORISE = "AUTORISE";
    public static final String REFUSE = "REFUSE";
    static final int TAILLE_MAX = 100;

    private final AuditAccesRepository repository;

    public AuditService(AuditAccesRepository repository) {
        this.repository = repository;
    }

    /** Ajoute une ligne par donneur concerne (un meme donneur n'est note qu'une fois par appel). */
    // Transaction propre : l'audit est souvent appele pendant une lecture en lecture seule (readOnly),
    // ou PostgreSQL refuse tout INSERT [SCRUM-256].
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void tracer(Long acteurId, String acteurRole, String action, String typeDonnee,
                       Collection<Long> donneurIds, String adresseIp) {
        LocalDateTime maintenant = LocalDateTime.now();
        List<AuditAccesDonneur> lignes = new ArrayList<>();
        for (Long donneurId : new LinkedHashSet<>(donneurIds)) {
            if (donneurId != null) {
                lignes.add(new AuditAccesDonneur(acteurId, acteurRole, action, typeDonnee, donneurId, adresseIp,
                        AUTORISE, maintenant));
            }
        }
        if (!lignes.isEmpty()) {
            repository.saveAll(lignes);
        }
    }

    /** Un acces refuse (401 ou 403). Le donneur vise n'est pas toujours connu. */
    @Transactional
    public void tracerRefus(Long acteurId, String acteurRole, String typeDonnee, String adresseIp) {
        repository.save(new AuditAccesDonneur(acteurId, acteurRole, "ACCES_REFUSE", typeDonnee, null, adresseIp,
                REFUSE, LocalDateTime.now()));
    }

    /** Ce que le donneur voit : qui a consulte ou modifie SES donnees, sans les adresses IP des autres. */
    @Transactional(readOnly = true)
    public AuditPageResponse consulterPourDonneur(Long donneurId, int page, int taille) {
        AuditPageResponse complet = consulter(java.util.Objects.requireNonNull(donneurId), null, null, null,
                page, taille);
        return new AuditPageResponse(complet.contenu().stream().map(AuditAccesResponse::sansAdresseIp).toList(),
                complet.page(), complet.taille(), complet.total());
    }

    /** Verifie que l'appel vient d'un ADMIN (en-tetes de la gateway) : 401 sans identite, 403 autre role. */
    public void verifierAdmin(String userIdHeader, String roleHeader) {
        if (userIdHeader == null || userIdHeader.isBlank()) {
            throw new NonAuthentifieException();
        }
        if (!ROLE_ADMIN.equals(roleHeader)) {
            throw new AccesRefuseException();
        }
    }

    /** Consultation filtree et paginee, la plus recente d'abord. Tous les filtres sont facultatifs. */
    @Transactional(readOnly = true)
    public AuditPageResponse consulter(Long donneurId, Long acteurId, LocalDateTime depuis,
                                       LocalDateTime jusqua, int page, int taille) {
        int tailleOk = Math.min(Math.max(taille, 1), TAILLE_MAX);
        int pageOk = Math.max(page, 0);

        Specification<AuditAccesDonneur> filtres = (racine, requete, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (donneurId != null) conditions.add(cb.equal(racine.get("donneurId"), donneurId));
            if (acteurId != null) conditions.add(cb.equal(racine.get("acteurId"), acteurId));
            if (depuis != null) conditions.add(cb.greaterThanOrEqualTo(racine.get("dateAcces"), depuis));
            if (jusqua != null) conditions.add(cb.lessThanOrEqualTo(racine.get("dateAcces"), jusqua));
            return cb.and(conditions.toArray(new Predicate[0]));
        };

        Page<AuditAccesDonneur> resultat = repository.findAll(filtres,
                PageRequest.of(pageOk, tailleOk, Sort.by(Sort.Direction.DESC, "dateAcces", "id")));
        return new AuditPageResponse(
                resultat.getContent().stream().map(AuditAccesResponse::from).toList(),
                pageOk, tailleOk, resultat.getTotalElements());
    }
}
