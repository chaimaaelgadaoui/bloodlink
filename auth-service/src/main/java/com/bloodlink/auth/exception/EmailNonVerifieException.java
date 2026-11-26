package com.bloodlink.auth.exception;

/** Mot de passe correct mais email pas encore confirme -> 403 [verification email]. */
public class EmailNonVerifieException extends RuntimeException {
    public EmailNonVerifieException() {
        super("Email non verifie : saisissez le code recu par email pour activer votre compte");
    }
}