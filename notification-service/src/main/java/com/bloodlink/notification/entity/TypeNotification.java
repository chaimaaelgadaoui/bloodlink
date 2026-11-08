package com.bloodlink.notification.entity;

/** Nature d'une notification. */
public enum TypeNotification {
    /** Un donneur compatible a ete trouve pour une demande urgente (SCRUM-68). */
    DEMANDE_URGENTE,
    /** Confirmation de la validation d'un don, avec les points gagnes (SCRUM-83). */
    CONFIRMATION_DON
}
