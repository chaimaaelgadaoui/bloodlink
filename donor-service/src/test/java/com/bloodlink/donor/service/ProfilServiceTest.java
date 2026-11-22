package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.ProfilRequest;
import com.bloodlink.donor.dto.ProfilResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.exception.AccesRefuseException;
import com.bloodlink.donor.exception.EmailDejaUtiliseException;
import com.bloodlink.donor.exception.NonAuthentifieException;
import com.bloodlink.donor.exception.ProfilIntrouvableException;
import com.bloodlink.donor.repository.DonneurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests du profil donneur [SCRUM-62] : identite, creation / modification, email unique. Sans base ni Spring [SCRUM-89]. */
class ProfilServiceTest {

    private final DonneurRepository repository = mock(DonneurRepository.class);
    private final EligibiliteCalculateur calculateur = mock(EligibiliteCalculateur.class);
    private final ProfilService service = new ProfilService(repository, calculateur);

    @BeforeEach
    void preparer() {
        // Par defaut : le donneur est eligible, et save renvoie l'objet enregistre
        when(calculateur.calculer(any(Donneur.class), any(LocalDate.class))).thenReturn(resultat("ELIGIBLE"));
        when(repository.save(any(Donneur.class))).thenAnswer(appel -> appel.getArgument(0));
    }

    private static EligibiliteCalculateur.Resultat resultat(String statut) {
        return new EligibiliteCalculateur.Resultat("ELIGIBLE".equals(statut), statut, null, List.of());
    }

    private static ProfilRequest requete(String email) {
        return new ProfilRequest("  Youssef Alaoui  ", email, " 0612345678 ", "O+",
                LocalDate.of(1995, 4, 12), 75.0, 31.6295, -7.9811);
    }

    private static Donneur donneurExistant(Long id, Long utilisateurId) {
        Donneur donneur = new Donneur();
        donneur.setId(id);
        donneur.setUtilisateurId(utilisateurId);
        donneur.setNom("Ancien nom");
        donneur.setEmail("ancien@example.com");
        return donneur;
    }

    // ---------- Identite transmise par la gateway ----------

    @Test
    @DisplayName("1. En-tetes valides (id 2, role DONNEUR) : renvoie l'id du compte")
    void identiteValide() {
        assertEquals(2L, service.verifierDonneur("2", "DONNEUR"));
    }

    @Test
    @DisplayName("2. Sans X-User-Id (absent ou vide) : 401")
    void sansIdentite() {
        assertThrows(NonAuthentifieException.class, () -> service.verifierDonneur(null, "DONNEUR"));
        assertThrows(NonAuthentifieException.class, () -> service.verifierDonneur("   ", "DONNEUR"));
    }

    @Test
    @DisplayName("3. X-User-Id qui n'est pas un nombre (tentative de triche) : 401")
    void identiteNonNumerique() {
        assertThrows(NonAuthentifieException.class, () -> service.verifierDonneur("abc", "DONNEUR"));
    }

    @Test
    @DisplayName("4. Role CENTRE ou absent : 403")
    void roleNonDonneur() {
        assertThrows(AccesRefuseException.class, () -> service.verifierDonneur("2", "CENTRE"));
        assertThrows(AccesRefuseException.class, () -> service.verifierDonneur("2", null));
    }

    // ---------- Consultation ----------

    @Test
    @DisplayName("5. Pas encore de profil : 404")
    void profilIntrouvable() {
        when(repository.findByUtilisateurId(9L)).thenReturn(Optional.empty());
        assertThrows(ProfilIntrouvableException.class, () -> service.consulter(9L));
    }

    @Test
    @DisplayName("6. Profil existant : renvoie SES donnees")
    void profilTrouve() {
        when(repository.findByUtilisateurId(2L)).thenReturn(Optional.of(donneurExistant(1L, 2L)));
        ProfilResponse profil = service.consulter(2L);
        assertEquals(1L, profil.id());
        assertEquals("Ancien nom", profil.nom());
    }

    // ---------- Creation / modification (PUT) ----------

    @Test
    @DisplayName("7. Premier PUT : profil cree (201), lie au compte, donnees nettoyees")
    void creation() {
        when(repository.findByUtilisateurId(2L)).thenReturn(Optional.empty());
        when(repository.existsByEmail("youssef@example.com")).thenReturn(false);

        ProfilService.Resultat resultat = service.enregistrer(2L, requete("  Youssef@Example.COM "));

        assertTrue(resultat.cree());
        ArgumentCaptor<Donneur> capture = ArgumentCaptor.forClass(Donneur.class);
        verify(repository).save(capture.capture());
        Donneur enregistre = capture.getValue();
        assertEquals(2L, enregistre.getUtilisateurId());
        assertEquals("youssef@example.com", enregistre.getEmail());
        assertEquals("Youssef Alaoui", enregistre.getNom());
        assertEquals("0612345678", enregistre.getTelephone());
        assertEquals("ELIGIBLE", enregistre.getStatutEligibilite());
    }

    @Test
    @DisplayName("8. Deuxieme PUT : le meme profil est modifie (200)")
    void modification() {
        when(repository.findByUtilisateurId(2L)).thenReturn(Optional.of(donneurExistant(1L, 2L)));
        when(repository.existsByEmailAndIdNot("youssef@example.com", 1L)).thenReturn(false);

        ProfilService.Resultat resultat = service.enregistrer(2L, requete("youssef@example.com"));

        assertFalse(resultat.cree());
        assertEquals(1L, resultat.profil().id());
        assertEquals("Youssef Alaoui", resultat.profil().nom());
    }

    @Test
    @DisplayName("9. Creation avec un email deja pris : 409 et rien n'est enregistre")
    void creationEmailPris() {
        when(repository.findByUtilisateurId(2L)).thenReturn(Optional.empty());
        when(repository.existsByEmail("youssef@example.com")).thenReturn(true);

        assertThrows(EmailDejaUtiliseException.class, () -> service.enregistrer(2L, requete("youssef@example.com")));
        verify(repository, never()).save(any(Donneur.class));
    }

    @Test
    @DisplayName("10. Modification avec l'email d'un autre donneur : 409")
    void modificationEmailPris() {
        when(repository.findByUtilisateurId(2L)).thenReturn(Optional.of(donneurExistant(1L, 2L)));
        when(repository.existsByEmailAndIdNot("youssef@example.com", 1L)).thenReturn(true);

        assertThrows(EmailDejaUtiliseException.class, () -> service.enregistrer(2L, requete("youssef@example.com")));
        verify(repository, never()).save(any(Donneur.class));
    }

    @Test
    @DisplayName("11. Le statut est calcule par le systeme (ici NON_ELIGIBLE), jamais choisi par le donneur")
    void statutCalcule() {
        when(calculateur.calculer(any(Donneur.class), any(LocalDate.class))).thenReturn(resultat("NON_ELIGIBLE"));
        when(repository.findByUtilisateurId(2L)).thenReturn(Optional.empty());
        when(repository.existsByEmail("youssef@example.com")).thenReturn(false);

        ProfilService.Resultat resultat = service.enregistrer(2L, requete("youssef@example.com"));

        assertEquals("NON_ELIGIBLE", resultat.profil().statutEligibilite());
    }

    @Test
    @DisplayName("12. Recalcul de la nuit : compte seulement les statuts qui changent")
    void recalculNocturne() {
        Donneur dejaEligible = donneurExistant(1L, 2L);
        dejaEligible.setStatutEligibilite("ELIGIBLE");
        Donneur redevientEligible = donneurExistant(2L, 3L);
        redevientEligible.setStatutEligibilite("NON_ELIGIBLE");
        when(repository.findAll()).thenReturn(List.of(dejaEligible, redevientEligible));

        assertEquals(1, service.recalculerTous(LocalDate.now()));
        assertEquals("ELIGIBLE", redevientEligible.getStatutEligibilite());
    }
}