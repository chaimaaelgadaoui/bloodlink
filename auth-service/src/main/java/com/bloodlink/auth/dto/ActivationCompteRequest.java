package com.bloodlink.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Le centre choisit son mot de passe avec le jeton recu par e-mail [SCRUM-251]. Memes regles qu'a l'inscription. */
public record ActivationCompteRequest(
        @NotBlank(message = "Le lien d'activation est incomplet")
        @Size(max = 100, message = "Lien d'activation invalide")
        String token,
        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caracteres")
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])(?!.*\\s).*$",
                 message = "Le mot de passe doit contenir une minuscule, une majuscule, un chiffre, un caractere special et aucun espace")
        String password) {
}
