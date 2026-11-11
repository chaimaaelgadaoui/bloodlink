package com.bloodlink.donor.exception;

/** Document inexistant ou appartenant a un autre donneur (404 volontaire) [SCRUM-74]. */
public class DocumentIntrouvableException extends RuntimeException {
    public DocumentIntrouvableException() {
        super("Document introuvable");
    }
}