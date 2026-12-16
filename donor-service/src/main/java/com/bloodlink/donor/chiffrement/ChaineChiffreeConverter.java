package com.bloodlink.donor.chiffrement;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Texte chiffre en base (AES-256-GCM), dechiffre a la lecture [SCRUM-102].
 * A poser avec @Convert(converter = ChaineChiffreeConverter.class) : le reste du code manipule la valeur en clair.
 * Instancie par Spring (SpringBeanContainer) : la cle est injectee, jamais ecrite ici.
 */
@Converter
public class ChaineChiffreeConverter implements AttributeConverter<String, String> {

    private final ChiffrementDonnees chiffrement;

    public ChaineChiffreeConverter(ChiffrementDonnees chiffrement) {
        this.chiffrement = chiffrement;
    }

    @Override
    public String convertToDatabaseColumn(String valeur) {
        return chiffrement.chiffrer(valeur);
    }

    @Override
    public String convertToEntityAttribute(String colonne) {
        return chiffrement.dechiffrer(colonne);
    }
}
