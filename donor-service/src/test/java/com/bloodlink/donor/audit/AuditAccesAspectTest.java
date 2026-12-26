package com.bloodlink.donor.audit;

import com.bloodlink.donor.dto.DonneurProcheResponse;
import com.bloodlink.donor.dto.DonneurRechercheResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.DonneurRepository;
import com.bloodlink.donor.service.AuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests de l'aspect d'audit [SCRUM-109] : qui / quoi / quel donneur, sans base ni contexte Spring. */
class AuditAccesAspectTest {

    private final AuditService auditService = mock(AuditService.class);
    private final DonneurRepository donneurRepository = mock(DonneurRepository.class);
    private Cible cible;

    /** Faux service : une methode par facon de designer le donneur concerne. */
    public static class Cible {
        @AuditAcces(action = "TEST_DONNEUR", type = "PROFIL", cible = AuditAcces.Cible.DONNEUR_EN_ARGUMENT)
        public String parDonneur(Long donneurId) {
            return "ok";
        }

        @AuditAcces(action = "TEST_COMPTE", type = "PROFIL", cible = AuditAcces.Cible.COMPTE_EN_ARGUMENT)
        public String parCompte(Long compteId) {
            return "ok";
        }

        @AuditAcces(action = "TEST_PROCHES", type = "PROFIL", cible = AuditAcces.Cible.DONNEURS_DU_RESULTAT)
        public List<DonneurProcheResponse> proches(List<DonneurProcheResponse> reponse) {
            return reponse;
        }

        @AuditAcces(action = "TEST_RECHERCHE", type = "PROFIL", cible = AuditAcces.Cible.DONNEURS_DU_RESULTAT)
        public List<DonneurRechercheResponse> recherche(List<DonneurRechercheResponse> reponse) {
            return reponse;
        }

        @AuditAcces(action = "TEST_ECHEC", type = "PROFIL", cible = AuditAcces.Cible.DONNEUR_EN_ARGUMENT)
        public String echoue(Long donneurId) {
            throw new IllegalStateException("profil introuvable");
        }

        public String sansAudit(Long donneurId) {
            return "ok";
        }
    }

    @BeforeEach
    void preparer() {
        AspectJProxyFactory fabrique = new AspectJProxyFactory(new Cible());
        fabrique.addAspect(new AuditAccesAspect(auditService, donneurRepository, new AdresseClient("")));
        cible = fabrique.getProxy();
    }

    @AfterEach
    void nettoyer() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void requeteAvec(String userId, String role) {
        MockHttpServletRequest requete = new MockHttpServletRequest();
        if (userId != null) requete.addHeader("X-User-Id", userId);
        if (role != null) requete.addHeader("X-User-Role", role);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(requete));
    }

    private static DonneurProcheResponse proche(Long id) {
        return new DonneurProcheResponse(id, 100 + id, "N", "0600", "O+", 33.5, -7.6, "ELIGIBLE", 1.0);
    }

    private static DonneurRechercheResponse recherche(Long compteId) {
        return new DonneurRechercheResponse(compteId, "O+", 33.5, -7.6, LocalDate.of(2026, 1, 1), "ELIGIBLE",
                LocalDate.of(1995, 1, 1), 70.0);
    }

    @Test
    @DisplayName("Un utilisateur connecte : acteur, role, action et donneur sont notes")
    void utilisateurConnecte() {
        requeteAvec("42", "CENTRE");

        cible.parDonneur(17L);

        verify(auditService).tracer(eq(42L), eq("CENTRE"), eq("TEST_DONNEUR"), eq("PROFIL"), eq(List.of(17L)), eq(null));
    }

    @Test
    @DisplayName("Sans en-tetes (appel de service a service) : acteur = SERVICE, sans id")
    void appelDeService() {
        requeteAvec(null, null);

        cible.parDonneur(17L);

        verify(auditService).tracer(eq(null), eq(AuditService.ROLE_SERVICE), eq("TEST_DONNEUR"), eq("PROFIL"), eq(List.of(17L)), eq(null));
    }

    @Test
    @DisplayName("Hors requete HTTP (tache planifiee) : acteur = SERVICE")
    void horsRequete() {
        cible.parDonneur(17L);

        verify(auditService).tracer(eq(null), eq(AuditService.ROLE_SERVICE), eq("TEST_DONNEUR"), eq("PROFIL"), eq(List.of(17L)), eq(null));
    }

    @Test
    @DisplayName("Un X-User-Id illisible ne fait pas planter l'acces : acteur sans id mais role garde")
    void identifiantIllisible() {
        requeteAvec("abc", "ADMIN");

        cible.parDonneur(17L);

        verify(auditService).tracer(eq(null), eq("ADMIN"), eq("TEST_DONNEUR"), eq("PROFIL"), eq(List.of(17L)), eq(null));
    }

    @Test
    @DisplayName("Cible = compte : l'id du PROFIL est retrouve a partir de l'id du compte")
    void parCompte() {
        Donneur donneur = new Donneur();
        donneur.setId(17L);
        when(donneurRepository.findByUtilisateurId(5L)).thenReturn(Optional.of(donneur));
        requeteAvec("5", "DONNEUR");

        cible.parCompte(5L);

        verify(auditService).tracer(eq(5L), eq("DONNEUR"), eq("TEST_COMPTE"), eq("PROFIL"), eq(List.of(17L)), eq(null));
    }

    @Test
    @DisplayName("Compte sans profil : rien n'a ete lu, rien n'est trace")
    void compteSansProfil() {
        when(donneurRepository.findByUtilisateurId(99L)).thenReturn(Optional.empty());

        cible.parCompte(99L);

        verify(auditService, never()).tracer(any(), anyString(), anyString(), anyString(), anyCollection(), any());
    }

    @Test
    @DisplayName("Liste de donneurs proches : une trace par donneur renvoye")
    void donneursProches() {
        cible.proches(List.of(proche(1L), proche(2L), proche(3L)));

        verify(auditService).tracer(eq(null), eq(AuditService.ROLE_SERVICE), eq("TEST_PROCHES"), eq("PROFIL"),
                eq(List.of(1L, 2L, 3L)), eq(null));
    }

    @Test
    @DisplayName("Resultat de recherche (id = compte) : les profils sont retrouves par leurs comptes")
    void rechercheParComptes() {
        Donneur d1 = new Donneur();
        d1.setId(11L);
        Donneur d2 = new Donneur();
        d2.setId(12L);
        when(donneurRepository.findByUtilisateurIdIn(List.of(7L, 8L))).thenReturn(List.of(d1, d2));

        cible.recherche(List.of(recherche(7L), recherche(8L)));

        verify(auditService).tracer(eq(null), eq(AuditService.ROLE_SERVICE), eq("TEST_RECHERCHE"), eq("PROFIL"),
                eq(List.of(11L, 12L)), eq(null));
    }

    @Test
    @DisplayName("Liste vide : aucune trace")
    void listeVide() {
        cible.proches(List.of());

        verify(auditService, never()).tracer(any(), anyString(), anyString(), anyString(), anyCollection(), any());
    }

    @Test
    @DisplayName("Si la methode echoue (exception), aucun acces n'a eu lieu : aucune trace")
    void methodeEnEchec() {
        requeteAvec("42", "CENTRE");

        assertThrows(IllegalStateException.class, () -> cible.echoue(17L));

        verify(auditService, never()).tracer(any(), anyString(), anyString(), anyString(), anyCollection(), any());
    }

    @Test
    @DisplayName("Une methode sans annotation n'est pas tracee")
    void sansAnnotation() {
        cible.sansAudit(17L);

        verify(auditService, never()).tracer(any(), anyString(), anyString(), anyString(), anyCollection(), any());
    }
}
