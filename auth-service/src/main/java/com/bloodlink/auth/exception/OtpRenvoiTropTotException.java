package com.bloodlink.auth.exception;

/** Nouveau code demande trop vite apres le precedent -> HTTP 429. */
public class OtpRenvoiTropTotException extends RuntimeException {
    public OtpRenvoiTropTotException(long delaiSecondes) {
        super("Attendez " + delaiSecondes + " secondes avant de demander un nouveau code");
    }
}
