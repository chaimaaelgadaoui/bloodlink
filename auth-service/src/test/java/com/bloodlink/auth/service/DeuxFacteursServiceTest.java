package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.dto.ActivationDeuxFacteursResponse;
import com.bloodlink.auth.dto.SetupDeuxFacteursResponse;
import com.bloodlink.auth.entity.CodeSecours;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.DeuxFacteursException;
import com.bloodlink.auth.repository.CodeSecoursRepository;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DeuxFacteursServiceTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final CodeSecoursRepository codes = mock(CodeSecoursRepository.class);
    private final TotpService totp = new TotpService();
    private final ChiffrementService chiffrement = new ChiffrementService(ChiffrementServiceTest.cleAleatoire());
    private final DeuxFacteursService service =
            new DeuxFacteursService(utilisateurs, codes, totp, chiffrement, "BloodLink");
    private Utilisateur u;

    @BeforeEach
    void compte() throws Exception {
        u = new Utilisateur();
        Field id = Utilisateur.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(u, 42L);
        u.setEmail("donneur@bloodlink.ma");
        when(utilisateurs.findById(42L)).thenReturn(Optional.of(u));
    }

    private String codeActuel(String secret) {
        return TotpService.calculer(TotpService.decoderBase32(secret), Instant.now().getEpochSecond() / 30);
    }

    @Test
    void parcoursCompletSetupActivationConnexion() {
        SetupDeuxFacteursResponse setup = service.configurer(42L);
        assertThat(setup.lienOtpauth()).startsWith("otpauth://totp/BloodLink:").contains(setup.secret());
        // le secret n'est jamais stocke en clair
        assertThat(u.getTotpSecretChiffre()).isNotBlank().doesNotContain(setup.secret());
        assertThat(u.isTotpActive()).isFalse();

        String code = codeActuel(setup.secret());
        ActivationDeuxFacteursResponse activation = service.activer(42L, code);
        assertThat(u.isTotpActive()).isTrue();
        assertThat(activation.codesSecours()).hasSize(10)
                .allMatch(c -> c.matches("[A-Z2-9]{5}-[A-Z2-9]{5}"));

        // le meme code ne peut pas resservir (anti-rejeu)
        assertThat(service.verifierCodeConnexion(42L, code)).isFalse();
    }

    @Test
    void activationRefuseeSiCodeFaux() {
        service.configurer(42L);
        assertThatThrownBy(() -> service.activer(42L, "000000")).isInstanceOf(DeuxFacteursException.class);
        assertThat(u.isTotpActive()).isFalse();
    }

    @Test
    void setupRefuseSiDejaActive() {
        u.setTotpActive(true);
        assertThatThrownBy(() -> service.configurer(42L))
                .isInstanceOf(DeuxFacteursException.class)
                .hasMessageContaining("deja activee");
    }

    @Test
    void codesDeSecoursHachesEtUsageUnique() {
        SetupDeuxFacteursResponse setup = service.configurer(42L);
        ActivationDeuxFacteursResponse activation = service.activer(42L, codeActuel(setup.secret()));
        ArgumentCaptor<CodeSecours> sauves = ArgumentCaptor.forClass(CodeSecours.class);
        verify(codes, org.mockito.Mockito.times(10)).save(sauves.capture());
        String premier = activation.codesSecours().get(0);
        assertThat(sauves.getAllValues()).noneMatch(c -> c.getEmpreinte().contains(premier.replace("-", "")));

        CodeSecours enBase = sauves.getAllValues().get(0);
        when(codes.findFirstByUtilisateurIdAndEmpreinteAndUtiliseFalse(eq(42L), anyString())).thenReturn(Optional.empty());
        when(codes.findFirstByUtilisateurIdAndEmpreinteAndUtiliseFalse(42L, enBase.getEmpreinte()))
                .thenReturn(Optional.of(enBase));
        // saisie en minuscules et sans tiret acceptee
        assertThat(service.verifierCodeConnexion(42L, premier.replace("-", "").toLowerCase())).isTrue();
        assertThat(enBase.isUtilise()).isTrue();
        assertThat(service.verifierCodeConnexion(42L, "ZZZZZ-ZZZZZ")).isFalse();
    }

    @Test
    void desactivationAvecCodeValide() {
        SetupDeuxFacteursResponse setup = service.configurer(42L);
        service.activer(42L, TotpService.calculer(TotpService.decoderBase32(setup.secret()),
                Instant.now().getEpochSecond() / 30 - 1));
        service.desactiver(42L, codeActuel(setup.secret()));
        assertThat(u.isTotpActive()).isFalse();
        assertThat(u.getTotpSecretChiffre()).isNull();
        verify(codes, org.mockito.Mockito.atLeast(2)).deleteByUtilisateurId(42L);
    }

    @Test
    void desactivationRefuseeSansCode() {
        u.setTotpActive(true);
        u.setTotpSecretChiffre(chiffrement.chiffrer(totp.nouveauSecret()));
        when(codes.findFirstByUtilisateurIdAndEmpreinteAndUtiliseFalse(anyLong(), any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.desactiver(42L, "000000")).isInstanceOf(DeuxFacteursException.class);
        assertThat(u.isTotpActive()).isTrue();
    }

    @Test
    void premiereConnexionActiveLaDoubleAuthentification() {
        SetupDeuxFacteursResponse setup = service.configurerPourConnexion(42L);
        // recharger la page : meme secret, donc meme QR code
        assertThat(service.configurerPourConnexion(42L).secret()).isEqualTo(setup.secret());

        assertThat(service.verifierCodeConnexion(42L, "000000")).isFalse();
        assertThat(u.isTotpActive()).isFalse();

        assertThat(service.verifierCodeConnexion(42L, codeActuel(setup.secret()))).isTrue();
        assertThat(u.isTotpActive()).isTrue();
        // codes de secours disponibles une seule fois
        assertThat(service.retirerCodesAMontrer(42L)).hasSize(10);
        assertThat(service.retirerCodesAMontrer(42L)).isNull();
    }

    @Test
    void premiereConnexionSansScanRefusee() {
        // aucun secret genere : rien ne peut etre valide
        assertThat(service.verifierCodeConnexion(42L, "123456")).isFalse();
        assertThat(u.isTotpActive()).isFalse();
    }
}
