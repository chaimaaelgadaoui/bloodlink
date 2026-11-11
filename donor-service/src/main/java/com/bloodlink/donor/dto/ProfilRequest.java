package com.bloodlink.donor.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.Period;

/**
 * Donnees modifiables du profil donneur [SCRUM-62].
 * Regles alignees sur le front (frontend/src/api/validation.ts, profileSchema).
 * dateDernierDon et statutEligibilite ne sont PAS modifiables par le donneur.
 */
public record ProfilRequest(

        @NotBlank(message = "Le nom est obligatoire")
        @Size(min = 2, max = 100, message = "Le nom doit contenir entre 2 et 100 caracteres")
        String nom,

        @NotBlank(message = "L'email est obligatoire")
        @Size(max = 254, message = "L'email ne doit pas depasser 254 caracteres")
        @Email(message = "Format d'email invalide")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
                 message = "L'email doit avoir la forme nom@domaine.extension (ex. nom@gmail.com)")
        String email,

        @NotBlank(message = "Le telephone est obligatoire")
        @Pattern(regexp = "^(?:\\+212[\\s-]?|0)[67](?:[\\s-]?\\d){8}$",
                 message = "Numero marocain invalide (ex. 0612345678 ou +212612345678)")
        String telephone,

        @NotBlank(message = "Le groupe sanguin est obligatoire")
        @Pattern(regexp = "^(A|B|AB|O)[+-]$",
                 message = "Groupe sanguin invalide : A+, A-, B+, B-, AB+, AB-, O+ ou O-")
        String groupeSanguin,

        @NotNull(message = "La date de naissance est obligatoire")
        @Past(message = "La date de naissance doit etre dans le passe")
        LocalDate dateNaissance,

        @NotNull(message = "Le poids est obligatoire")
        @DecimalMin(value = "50", message = "Le poids minimum pour donner son sang est 50 kg")
        @DecimalMax(value = "500", message = "Poids invalide")
        Double poids,

        @NotNull(message = "La latitude est obligatoire")
        @DecimalMin(value = "-90", message = "Latitude invalide")
        @DecimalMax(value = "90", message = "Latitude invalide")
        Double latitude,

        @NotNull(message = "La longitude est obligatoire")
        @DecimalMin(value = "-180", message = "Longitude invalide")
        @DecimalMax(value = "180", message = "Longitude invalide")
        Double longitude
) {

    /** Age du donneur : 18 a 65 ans. */
    @JsonIgnore
    @AssertTrue(message = "L'age du donneur doit etre compris entre 18 et 65 ans")
    public boolean isAgeValide() {
        if (dateNaissance == null) {
            return true; // deja signale par @NotNull
        }
        int age = Period.between(dateNaissance, LocalDate.now()).getYears();
        return age >= 18 && age <= 65;
    }
}