package com.bloodlink.donor.chiffrement;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.time.LocalDate;

/**
 * Date chiffree en base [SCRUM-102] : la date (format ISO 2026-12-01) est chiffree comme un texte.
 * Une ancienne valeur en clair (avant la migration) est relue telle quelle.
 */
@Converter
public class DateChiffreeConverter implements AttributeConverter<LocalDate, String> {

    private final ChiffrementDonnees chiffrement;

    public DateChiffreeConverter(ChiffrementDonnees chiffrement) {
        this.chiffrement = chiffrement;
    }

    @Override
    public String convertToDatabaseColumn(LocalDate date) {
        return date == null ? null : chiffrement.chiffrer(date.toString());
    }

    @Override
    public LocalDate convertToEntityAttribute(String colonne) {
        String clair = chiffrement.dechiffrer(colonne);
        return clair == null || clair.isBlank() ? null : LocalDate.parse(clair.trim());
    }
}
