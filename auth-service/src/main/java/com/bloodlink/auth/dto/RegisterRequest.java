package com.bloodlink.auth.dto;

import com.bloodlink.auth.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

        @NotBlank(message = "Le nom est obligatoire")
        String nom,

        // Email : format valide + domaine avec extension (ex. .com, .ma), 254 caracteres max
        @NotBlank(message = "L'email est obligatoire")
        @Size(max = 254, message = "L'email ne doit pas depasser 254 caracteres")
        @Email(message = "Format d'email invalide")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
                 message = "L'email doit avoir la forme nom@domaine.extension (ex. nom@gmail.com)")
        String email,

        // Mot de passe fort : 8-72 caracteres (limite BCrypt), minuscule, majuscule,
        // chiffre, caractere special, sans espace
        @NotBlank(message = "Le mot de passe est obligatoire")
        @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caracteres")
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s])(?!.*\\s).*$",
                 message = "Le mot de passe doit contenir une minuscule, une majuscule, un chiffre, un caractere special et aucun espace")
        String password,

        @NotNull(message = "Le role est obligatoire")
        Role role
) {
}