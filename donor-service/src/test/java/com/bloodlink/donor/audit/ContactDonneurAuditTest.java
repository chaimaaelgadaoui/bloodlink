package com.bloodlink.donor.audit;

import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.exception.ProfilIntrouvableException;
import com.bloodlink.donor.repository.DonneurRepository;
import com.bloodlink.donor.service.AuditService;
import com.bloodlink.donor.service.ContactDonneurService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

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

/** [SCRUM-109] Chaque lecture des coordonnees d'un donneur par un service est tracee (id du PROFIL). */
class ContactDonneurAuditTest {

    private final AuditService auditService = mock(AuditService.class);
    private final DonneurRepository repository = mock(DonneurRepository.class);

    private ContactDonneurService serviceAudite() {
        AspectJProxyFactory fabrique = new AspectJProxyFactory(new ContactDonneurService(repository));
        fabrique.setProxyTargetClass(true);
        fabrique.addAspect(new AuditAccesAspect(auditService, repository, new AdresseClient("")));
        return fabrique.getProxy();
    }

    private static Donneur profil5Compte17() {
        Donneur d = new Donneur();
        d.setId(5L);
        d.setUtilisateurId(17L);
        return d;
    }

    @Test
    @DisplayName("Lecture par compte : trace avec l'id du PROFIL, acteur SERVICE")
    void parCompteTrace() {
        when(repository.findByUtilisateurId(17L)).thenReturn(Optional.of(profil5Compte17()));

        serviceAudite().parCompte(17L);

        verify(auditService).tracer(eq(null), eq(AuditService.ROLE_SERVICE), eq("CONTACT_CONSULTE"), eq("PROFIL"),
                eq(List.of(5L)), eq(null));
    }

    @Test
    @DisplayName("Lecture par profil : trace avec l'id du PROFIL")
    void parProfilTrace() {
        when(repository.findById(5L)).thenReturn(Optional.of(profil5Compte17()));

        serviceAudite().parProfil(5L);

        verify(auditService).tracer(eq(null), eq(AuditService.ROLE_SERVICE), eq("CONTACT_CONSULTE"), eq("PROFIL"),
                eq(List.of(5L)), eq(null));
    }

    @Test
    @DisplayName("Donneur introuvable : rien n'a ete lu, rien n'est trace")
    void introuvableNonTrace() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ProfilIntrouvableException.class, () -> serviceAudite().parProfil(99L));

        verify(auditService, never()).tracer(any(), anyString(), anyString(), anyString(), anyCollection(), any());
    }
}
