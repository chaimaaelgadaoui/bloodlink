package com.bloodlink.loyalty.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Titre et description de la documentation Swagger du loyalty-service [SCRUM-97]. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI loyaltyServiceOpenApi() {
        return new OpenAPI().info(new Info()
                .title("BloodLink - loyalty-service")
                .version("1.0")
                .description("""
                        API de fidelite : points, niveaux, recompenses, partenaires et codes a usage unique.

                        **Evenement Kafka consomme** : `don-valide` (credite les points, une seule fois par don). \
                        **Evenement publie** : `points-credites`.

                        **Authentification** : les en-tetes `X-User-Id` et `X-User-Role` sont ajoutes par la gateway \
                        (port 8080) apres verification du JWT. Pour tester ici, directement sur le service, saisir ces \
                        en-tetes a la main (developpement uniquement)."""));
    }
}
