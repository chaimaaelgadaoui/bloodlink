package com.bloodlink.auth.exception;

/** Route /api/admin/** appelee par un autre role qu'ADMIN -> 403 [SCRUM-251]. */
public class AccesAdminRefuseException extends RuntimeException {
    public AccesAdminRefuseException() {
        super("Acces reserve a l'administrateur BloodLink");
    }
}
