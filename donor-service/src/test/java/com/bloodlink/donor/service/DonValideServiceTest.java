package com.bloodlink.donor.service;

import com.bloodlink.donor.entity.DonHistorique;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.event.DonValideEvent;
import com.bloodlink.donor.repository.DonHistoriqueRepository;
import com.bloodlink.donor.repository.DonneurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests unitaires du traitement d'un don valide [SCRUM-73]. Repositories simules (Mockito). */
@ExtendWith(MockitoExtension.class)
class DonValideServiceTest {

    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 6);

    @Mock
    private DonneurRepository donneurRepository;

    @Mock
    private DonHistoriqueRepository historiqueRepository;

    private DonValideService service;
    private Donneur youssef;

    @BeforeEach
    void preparer() {
        // Le VRAI calculateur de SCRUM-72 : 18-65 ans, 50 kg, 56 jours
        service = new DonValideService(donneurRepository, historiqueRepository,
                new EligibiliteCalculateur(18, 65, 50, 56));

        youssef = new Donneur();
        youssef.setId(1L);
        youssef.setDateNaissance(LocalDate.of(1995, 4, 12));
        youssef.setPoids(75);
        youssef.setStatutEligibilite(EligibiliteCalculateur.ELIGIBLE);
    }

    private DonValideEvent don(Long donId, Long donneurId, LocalDateTime date) {
        return new DonValideEvent("evt-" + donId, donId, 7L, donneurId, 3L, "O_POSITIF", 450, date);
    }

    @Test
    @DisplayName("1. Critere : apres validation du don, le donneur devient NON_ELIGIBLE")
    void apresValidationNonEligible() {
        when(donneurRepository.findByUtilisateurId(1L)).thenReturn(Optional.of(youssef));

        var resultat = service.traiter(don(15L, 1L, AUJOURDHUI.atTime(10, 30)), AUJOURDHUI);

        assertEquals(DonValideService.Resultat.TRAITE, resultat);
        assertEquals(AUJOURDHUI, youssef.getDateDernierDon());
        assertEquals(EligibiliteCalculateur.NON_ELIGIBLE, youssef.getStatutEligibilite());
        verify(donneurRepository).save(youssef);

        ArgumentCaptor<DonHistorique> captor = ArgumentCaptor.forClass(DonHistorique.class);
        verify(historiqueRepository).save(captor.capture());
        assertEquals(15L, captor.getValue().getDonId());
        assertEquals(1L, captor.getValue().getDonneurId());
        assertEquals(450, captor.getValue().getQuantite());
    }

    @Test
    @DisplayName("2. Doublon : le meme don deja dans l'historique est ignore")
    void doublonIgnore() {
        when(historiqueRepository.existsByDonId(15L)).thenReturn(true);

        var resultat = service.traiter(don(15L, 1L, AUJOURDHUI.atTime(10, 30)), AUJOURDHUI);

        assertEquals(DonValideService.Resultat.DOUBLON, resultat);
        verify(donneurRepository, never()).save(any());
        verify(historiqueRepository, never()).save(any());
    }

    @Test
    @DisplayName("3. Donneur introuvable : rien n'est enregistre")
    void donneurInconnu() {
        when(donneurRepository.findByUtilisateurId(99L)).thenReturn(Optional.empty());

        var resultat = service.traiter(don(15L, 99L, AUJOURDHUI.atTime(10, 30)), AUJOURDHUI);

        assertEquals(DonValideService.Resultat.DONNEUR_INCONNU, resultat);
        verify(donneurRepository, never()).save(any());
        verify(historiqueRepository, never()).save(any());
    }

    @Test
    @DisplayName("4. Message incomplet (pas de donId) : ignore")
    void evenementIncomplet() {
        var resultat = service.traiter(don(null, 1L, AUJOURDHUI.atTime(10, 30)), AUJOURDHUI);

        assertEquals(DonValideService.Resultat.INVALIDE, resultat);
        verify(historiqueRepository, never()).save(any());
    }

    @Test
    @DisplayName("5. Vieux don arrive en retard : la date la plus recente est gardee")
    void vieuxDonEnRetard() {
        youssef.setDateDernierDon(LocalDate.of(2026, 11, 1));
        when(donneurRepository.findByUtilisateurId(1L)).thenReturn(Optional.of(youssef));

        service.traiter(don(9L, 1L, LocalDate.of(2026, 9, 1).atTime(9, 0)), AUJOURDHUI);

        assertEquals(LocalDate.of(2026, 11, 1), youssef.getDateDernierDon());
        assertEquals(EligibiliteCalculateur.NON_ELIGIBLE, youssef.getStatutEligibilite());
        verify(historiqueRepository).save(any());
    }

    @Test
    @DisplayName("6. Don valide il y a plus de 56 jours : le donneur reste ELIGIBLE")
    void donAncienResteEligible() {
        when(donneurRepository.findByUtilisateurId(1L)).thenReturn(Optional.of(youssef));
        LocalDate ilYa100Jours = AUJOURDHUI.minusDays(100);

        service.traiter(don(5L, 1L, ilYa100Jours.atTime(8, 0)), AUJOURDHUI);

        assertEquals(ilYa100Jours, youssef.getDateDernierDon());
        assertEquals(EligibiliteCalculateur.ELIGIBLE, youssef.getStatutEligibilite());
    }
}