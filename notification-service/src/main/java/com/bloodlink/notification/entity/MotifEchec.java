package com.bloodlink.notification.entity;

/** Causes d'echec enregistrees (codes courts, sans donnee personnelle). */
public enum MotifEchec {
    /** Le donor-service ne connait pas ce donneur (404). */
    DONNEUR_INTROUVABLE,
    /** Le donor-service n'a pas pu etre interroge (injoignable, erreur 5xx...). */
    CONTACT_INDISPONIBLE,
    EMAIL_ABSENT,
    TELEPHONE_ABSENT,
    /** Le serveur SMTP a refuse ou n'a pas repondu. */
    ENVOI_IMPOSSIBLE
}
