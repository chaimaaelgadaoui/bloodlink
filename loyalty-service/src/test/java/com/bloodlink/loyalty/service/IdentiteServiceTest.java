package com.bloodlink.loyalty.service;

import java.util.Optional;

import com.bloodlink.loyalty.client.DonneurIdentiteClient;
import com.bloodlink.loyalty.client.DonneurServiceIndisponibleException;
import com.bloodlink.loyalty.exception.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class IdentiteServiceTest {

    private DonneurIdentiteClient client;
    private IdentiteService service;

    @BeforeEach
    void init() {
        client = mock(DonneurIdentiteClient.class);
        service = new IdentiteService(client);
    }

    private void assertApi(Runnable action, HttpStatus statut, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(statut);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }

    @Test
    void authentifie_401_sansHeaderOuIllisible() {
        assertApi(() -> service.authentifie(null), HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE");
        assertApi(() -> service.authentifie(" "), HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE");
        assertApi(() -> service.authentifie("abc"), HttpStatus.UNAUTHORIZED, "NON_AUTHENTIFIE");
        assertThat(service.authentifie(" 7 ")).isEqualTo(7L);
    }

    @Test
    void roles_403() {
        assertApi(() -> service.admin("1", "DONNEUR"), HttpStatus.FORBIDDEN, "ACCES_REFUSE");
        assertApi(() -> service.admin("1", null), HttpStatus.FORBIDDEN, "ACCES_REFUSE");
        assertApi(() -> service.donneurId("1", "ADMIN"), HttpStatus.FORBIDDEN, "ACCES_REFUSE");
        assertApi(() -> service.donneurId("1", "CENTRE"), HttpStatus.FORBIDDEN, "ACCES_REFUSE");
        verifyNoInteractions(client);
    }

    @Test
    void donneurId_convertitLeCompteEnProfil() {
        when(client.donneurIdPourCompte(7L)).thenReturn(Optional.of(17L));

        assertThat(service.donneurId("7", "DONNEUR")).isEqualTo(17L);
    }

    @Test
    void donneurSansProfil_404() {
        when(client.donneurIdPourCompte(7L)).thenReturn(Optional.empty());

        assertApi(() -> service.donneurId("7", "DONNEUR"), HttpStatus.NOT_FOUND, "PROFIL_DONNEUR_ABSENT");
    }

    @Test
    void donorServiceIndisponible_503_sansContournement() {
        when(client.donneurIdPourCompte(7L)).thenThrow(new DonneurServiceIndisponibleException("indisponible", null));

        assertApi(() -> service.donneurId("7", "DONNEUR"), HttpStatus.SERVICE_UNAVAILABLE, "DONOR_SERVICE_INDISPONIBLE");
    }
}
