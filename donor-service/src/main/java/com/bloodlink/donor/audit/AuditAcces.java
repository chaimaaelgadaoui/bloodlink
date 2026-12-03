package com.bloodlink.donor.audit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A poser sur une methode de service qui lit ou modifie des donnees de donneur [SCRUM-109].
 * Apres un retour normal (pas d'exception), l'aspect {@link AuditAccesAspect} ajoute une ligne
 * au journal d'audit : qui (en-tetes de la gateway), quoi ({@link #action()}), quel donneur, quand.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface AuditAcces {

    /** Nom de l'action tracee, ex. PROFIL_CONSULTE. */
    String action();

    /** Type de donnee concernee : PROFIL, DOCUMENT, HISTORIQUE, MATCHING. */
    String type();

    /** Comment retrouver le ou les donneurs concernes. */
    Cible cible();

    enum Cible {
        /** Le 1er argument de la methode est l'id du PROFIL donneur. */
        DONNEUR_EN_ARGUMENT,
        /** Le 1er argument de la methode est l'id du COMPTE (X-User-Id) : on retrouve le profil. */
        COMPTE_EN_ARGUMENT,
        /** La methode renvoie une liste de donneurs (DonneurProcheResponse ou DonneurRechercheResponse). */
        DONNEURS_DU_RESULTAT
    }
}
