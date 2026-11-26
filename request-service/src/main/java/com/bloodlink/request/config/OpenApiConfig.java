package com.bloodlink.request.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Titre et description de la documentation Swagger du request-service [SCRUM-92]. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI requestServiceOpenApi() {
        return new OpenAPI().info(new Info()
                .title("BloodLink - request-service")
                .version("1.0")
                .description("""
                        API des demandes de sang : creation, reponses des donneurs, suivi, validation des dons, expiration.

                        **API frontend (`/api/**`)** : utilisee par le frontend via la gateway (port 8080). \
                        L'utilisateur est identifie par son JWT (en-tete `Authorization: Bearer ...`).

                        **Evenements Kafka publies** : `demande-creee`, `don-valide`. \
                        **Evenement consomme** : `donneurs-trouves`."""));
    }
}