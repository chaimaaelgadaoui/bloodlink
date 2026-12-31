package com.bloodlink.donor.audit;

import com.bloodlink.donor.service.AuditService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Trace les acces REFUSES (401, 403) aux donnees des donneurs [SCRUM-109].
 * Ne voit que les refus du donor-service : ceux de la gateway n'arrivent pas jusqu'ici.
 * Un echec d'ecriture est journalise sans changer la reponse (l'acces est deja refuse).
 */
@Component
public class AuditRefusFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuditRefusFilter.class);

    private final AuditService auditService;
    private final AdresseClient adresseClient;

    public AuditRefusFilter(AuditService auditService, AdresseClient adresseClient) {
        this.auditService = auditService;
        this.adresseClient = adresseClient;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest requete) {
        String chemin = requete.getRequestURI();
        return !(chemin.startsWith("/api/donors") || chemin.startsWith("/internal/donors")
                || chemin.startsWith("/api/admin/audit"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest requete, HttpServletResponse reponse, FilterChain chaine)
            throws ServletException, IOException {
        chaine.doFilter(requete, reponse);
        int statut = reponse.getStatus();
        if (statut != HttpServletResponse.SC_UNAUTHORIZED && statut != HttpServletResponse.SC_FORBIDDEN) {
            return;
        }
        try {
            String role = requete.getHeader("X-User-Role");
            auditService.tracerRefus(identifiant(requete.getHeader("X-User-Id")),
                    role == null || role.isBlank() ? "ANONYME" : tronquer(role.trim()),
                    type(requete.getRequestURI()), adresseClient.lire(requete));
        } catch (RuntimeException e) {
            log.error("Acces refuse non trace ({})", e.getClass().getSimpleName());
        }
    }

    private static String type(String chemin) {
        if (chemin.contains("/documents")) return "DOCUMENT";
        if (chemin.contains("/donations")) return "HISTORIQUE";
        return "PROFIL";
    }

    private static String tronquer(String role) {
        return role.length() > 30 ? role.substring(0, 30) : role;
    }

    private static Long identifiant(String valeur) {
        try {
            return valeur == null ? null : Long.valueOf(valeur.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
