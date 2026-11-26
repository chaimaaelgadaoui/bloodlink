package com.bloodlink.auth.exception;

/** Code de verification faux, expire ou bloque -> 400 [verification email]. */
public class CodeVerificationInvalideException extends RuntimeException {
    public CodeVerificationInvalideException(String message) {
        super(message);
    }
}