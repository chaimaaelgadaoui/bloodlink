package com.bloodlink.donor.exception;

/** Role autre que DONNEUR -> HTTP 403. */
public class AccesRefuseException extends RuntimeException {
    public AccesRefuseException() {
        super("Acces reserve aux donneurs");
    }
}