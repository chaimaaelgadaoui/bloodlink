package com.bloodlink.matching.domain;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.bloodlink.matching.domain.GroupeSanguin.*;

/**
 * Table de compatibilité des globules rouges.
 * Pour chaque groupe RECEVEUR, la liste des groupes DONNEURS compatibles.
 */
public final class CompatibiliteSanguine {

    private static final Map<GroupeSanguin, Set<GroupeSanguin>> DONNEURS_COMPATIBLES = new EnumMap<>(GroupeSanguin.class);

    static {
        DONNEURS_COMPATIBLES.put(O_NEGATIF,  EnumSet.of(O_NEGATIF));
        DONNEURS_COMPATIBLES.put(O_POSITIF,  EnumSet.of(O_NEGATIF, O_POSITIF));
        DONNEURS_COMPATIBLES.put(A_NEGATIF,  EnumSet.of(O_NEGATIF, A_NEGATIF));
        DONNEURS_COMPATIBLES.put(A_POSITIF,  EnumSet.of(O_NEGATIF, O_POSITIF, A_NEGATIF, A_POSITIF));
        DONNEURS_COMPATIBLES.put(B_NEGATIF,  EnumSet.of(O_NEGATIF, B_NEGATIF));
        DONNEURS_COMPATIBLES.put(B_POSITIF,  EnumSet.of(O_NEGATIF, O_POSITIF, B_NEGATIF, B_POSITIF));
        DONNEURS_COMPATIBLES.put(AB_NEGATIF, EnumSet.of(O_NEGATIF, A_NEGATIF, B_NEGATIF, AB_NEGATIF));
        DONNEURS_COMPATIBLES.put(AB_POSITIF, EnumSet.allOf(GroupeSanguin.class));
    }

    private CompatibiliteSanguine() {}

    /** Groupes de donneurs qui peuvent donner au receveur. */
    public static Set<GroupeSanguin> donneursCompatibles(GroupeSanguin receveur) {
        return Collections.unmodifiableSet(DONNEURS_COMPATIBLES.get(receveur));
    }

    /** Le donneur peut-il donner au receveur ? */
    public static boolean estCompatible(GroupeSanguin donneur, GroupeSanguin receveur) {
        return DONNEURS_COMPATIBLES.get(receveur).contains(donneur);
    }
}