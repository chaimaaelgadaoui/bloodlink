package com.bloodlink.matching.domain;

public enum GroupeSanguin {
    O_NEGATIF("O-"), O_POSITIF("O+"),
    A_NEGATIF("A-"), A_POSITIF("A+"),
    B_NEGATIF("B-"), B_POSITIF("B+"),
    AB_NEGATIF("AB-"), AB_POSITIF("AB+");

    private final String symbole;

    GroupeSanguin(String symbole) {
        this.symbole = symbole;
    }

    public String symbole() {
        return symbole;
    }

    /** Accepte "O_NEGATIF" ou "O-" (sans tenir compte des majuscules). Renvoie null si inconnu. */
    public static GroupeSanguin depuis(String valeur) {
        if (valeur == null) return null;
        String v = valeur.trim().toUpperCase();
        for (GroupeSanguin g : values()) {
            if (g.name().equals(v) || g.symbole.equals(v)) return g;
        }
        return null;
    }
}