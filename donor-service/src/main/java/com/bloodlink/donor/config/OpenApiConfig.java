package com.bloodlink.donor.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Titre et description de la documentation Swagger du donor-service [SCRUM-89]. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI donorServiceOpenApi() {
        return new OpenAPI().info(new Info()
                .title("BloodLink - donor-service")
                .version("1.0")
                .description("""
                        API des donneurs : profil, eligibilite, historique des dons et documents.

                        **Authentification** : les en-tetes `X-User-Id` et `X-User-Role` ne sont jamais \
                        envoyes par le client. La gateway (port 8080) les ajoute apres avoir verifie le JWT, \
                        et supprime ceux qu'un client essaierait d'envoyer.

                        **Routes `/internal/**`** : reservees aux appels entre services, jamais exposees \
                        par la gateway."""));
    }
}