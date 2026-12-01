package com.bloodlink.auth.exception;

/** Mot de passe correct mais compte desactive par l'administrateur -> 403 [SCRUM-251]. Les donnees sont conservees. */
public class CompteDesactiveException extends RuntimeException {
    public CompteDesactiveException() {
        super("Compte desactive : contactez l'administrateur BloodLink pour le reactiver");
    }
}
