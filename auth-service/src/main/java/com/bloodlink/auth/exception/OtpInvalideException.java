package com.bloodlink.auth.exception;

/** Code OTP incorrect, expire ou trop d'essais -> HTTP 401. */
public class OtpInvalideException extends RuntimeException {
    public OtpInvalideException(String message) {
        super(message);
    }
}
