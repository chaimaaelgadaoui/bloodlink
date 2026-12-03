package com.bloodlink.donor.chiffrement;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Nombre chiffre en base (ex. le poids, donnee medicale) [SCRUM-102].
 * Une ancienne valeur en clair (avant la migration) est relue telle quelle.
 */
@Converter
public class NombreChiffreConverter implements AttributeConverter<Double, String> {

    private final ChiffrementDonnees chiffrement;

    public NombreChiffreConverter(ChiffrementDonnees chiffrement) {
        this.chiffrement = chiffrement;
    }

    @Override
    public String convertToDatabaseColumn(Double nombre) {
        return nombre == null ? null : chiffrement.chiffrer(Double.toString(nombre));
    }

    @Override
    public Double convertToEntityAttribute(String colonne) {
        String clair = chiffrement.dechiffrer(colonne);
        return clair == null || clair.isBlank() ? null : Double.valueOf(clair.trim());
    }
}
