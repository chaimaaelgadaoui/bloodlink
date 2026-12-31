package com.bloodlink.donor.audit;

import com.bloodlink.donor.dto.DonneurProcheResponse;
import com.bloodlink.donor.dto.DonneurRechercheResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.DonneurRepository;
import com.bloodlink.donor.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.List;

/**
 * Aspect Spring AOP du journal d'audit [SCRUM-109] : apres chaque methode marquee {@link AuditAcces}
 * qui se termine normalement, note qui (en-tetes X-User-Id / X-User-Role poses par la gateway),
 * quoi et quel donneur. Un appel sans en-tetes vient d'un autre service : acteur = SERVICE.
 * Si l'ecriture de l'audit echoue, l'exception remonte : pas d'acces sans trace.
 */
@Aspect
@Component
public class AuditAccesAspect {

    static final String HEADER_USER_ID = "X-User-Id";
    static final String HEADER_USER_ROLE = "X-User-Role";

    private final AuditService auditService;
    private final DonneurRepository donneurRepository;
    private final AdresseClient adresseClient;

    public AuditAccesAspect(AuditService auditService, DonneurRepository donneurRepository,
                            AdresseClient adresseClient) {
        this.adresseClient = adresseClient;
        this.auditService = auditService;
        this.donneurRepository = donneurRepository;
    }

    @AfterReturning(pointcut = "@annotation(audit)", returning = "resultat")
    public void tracer(JoinPoint point, AuditAcces audit, Object resultat) {
        List<Long> donneurs = donneursConcernes(audit.cible(), point.getArgs(), resultat);
        if (donneurs.isEmpty()) {
            return;
        }
        Long acteurId = null;
        String role = AuditService.ROLE_SERVICE;
        HttpServletRequest requete = requeteCourante();
        if (requete != null) {
            String roleHeader = requete.getHeader(HEADER_USER_ROLE);
            if (roleHeader != null && !roleHeader.isBlank()) {
                role = roleHeader.trim();
                acteurId = versLong(requete.getHeader(HEADER_USER_ID));
            }
        }
        auditService.tracer(acteurId, role, audit.action(), audit.type(), donneurs, adresseClient.lire(requete));
    }

    private List<Long> donneursConcernes(AuditAcces.Cible cible, Object[] arguments, Object resultat) {
        List<Long> ids = new ArrayList<>();
        switch (cible) {
            case DONNEUR_EN_ARGUMENT -> {
                if (arguments.length > 0 && arguments[0] instanceof Long donneurId) {
                    ids.add(donneurId);
                }
            }
            case COMPTE_EN_ARGUMENT -> {
                if (arguments.length > 0 && arguments[0] instanceof Long compteId) {
                    donneurRepository.findByUtilisateurId(compteId).map(Donneur::getId).ifPresent(ids::add);
                }
            }
            case DONNEURS_DU_RESULTAT -> {
                if (resultat instanceof List<?> liste) {
                    List<Long> comptes = new ArrayList<>();
                    for (Object element : liste) {
                        if (element instanceof DonneurProcheResponse proche) {
                            ids.add(proche.id());              // id du profil donneur
                        } else if (element instanceof DonneurRechercheResponse recherche) {
                            comptes.add(recherche.id());       // id du COMPTE : on retrouve les profils
                        }
                    }
                    if (!comptes.isEmpty()) {
                        donneurRepository.findByUtilisateurIdIn(comptes).forEach(d -> ids.add(d.getId()));
                    }
                }
            }
        }
        return ids;
    }

    private static HttpServletRequest requeteCourante() {
        RequestAttributes attributs = RequestContextHolder.getRequestAttributes();
        return attributs instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
    }

    private static Long versLong(String valeur) {
        try {
            return valeur == null ? null : Long.valueOf(valeur.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
