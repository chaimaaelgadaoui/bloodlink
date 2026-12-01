package com.bloodlink.center.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Titre et description de la documentation Swagger du center-service [SCRUM-97]. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI centerServiceOpenApi() {
        return new OpenAPI().info(new Info()
                .title("BloodLink - center-service")
                .version("1.0")
                .description("""
                        API des centres de transfusion : fiche centre, stock de sang et seuils d'alerte.

                        **Evenement Kafka consomme** : `don-valide` (augmente le stock, une seule fois par don).

                        **Authentification** : les en-tetes `X-User-Id` et `X-User-Role` sont ajoutes par la gateway \
                        (port 8080) apres verification du JWT. Pour tester ici, directement sur le service, saisir ces \
                        en-tetes a la main (developpement uniquement)."""));
    }
}
