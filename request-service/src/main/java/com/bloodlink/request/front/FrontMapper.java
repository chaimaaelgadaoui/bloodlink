package com.bloodlink.request.front;

import com.bloodlink.request.client.CentreClient;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.Don;
import com.bloodlink.request.enums.GroupeSanguin;
import com.bloodlink.request.enums.NiveauUrgence;
import com.bloodlink.request.enums.StatutDemande;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.EnumMap;
import java.util.Map;

/** Convertit les données entre le format du frontend (models.ts) et celui du request-service. */
public final class FrontMapper {

    private FrontMapper() {}

    private static final Map<GroupeSanguin, String> SYMBOLES = new EnumMap<>(Map.of(
            GroupeSanguin.A_POSITIF, "A+", GroupeSanguin.A_NEGATIF, "A-",
            GroupeSanguin.B_POSITIF, "B+", GroupeSanguin.B_NEGATIF, "B-",
            GroupeSanguin.AB_POSITIF, "AB+", GroupeSanguin.AB_NEGATIF, "AB-",
            GroupeSanguin.O_POSITIF, "O+", GroupeSanguin.O_NEGATIF, "O-"));

    // ---------- Formats échangés avec le frontend ----------

    public record CreerDemandeFront(String groupeSanguinDemande, Integer quantiteNecessaire,
                                    String urgence, String dateExpiration) {}

    public record RepondreFront(String reponse) {}

    public record DemandeFront(Long id, Long centreId, String groupeSanguinDemande, Integer quantiteNecessaire,
                               String urgence, String statut, LocalDateTime dateCreation,
                               LocalDateTime dateExpiration, String reponse, CentreFront centre) {}

    /** Fiche du centre (models.ts : Centre). id = id de la fiche, different de DemandeFront.centreId (id du compte). */
    public record CentreFront(Long id, String nom, String adresse, Double latitude, Double longitude,
                              String telephone) {}

    public record DonFront(Long id, Long donneurId, Long centreId, Long demandeId, Integer quantite,
                           LocalDateTime datePrelevement, String statut) {}

    public record DonneurFront(Long id, String nom, String email, String telephone, String groupeSanguin,
                               String dateNaissance, Double poids, Double latitude, Double longitude,
                               String dateDernierDon, String statutEligibilite) {}

    public record ReponseFront(DonneurFront donneur, String reponse, DonFront don) {}

    // ---------- Conversions ----------

    public static String groupe(GroupeSanguin g) {
        return g == null ? null : SYMBOLES.get(g);
    }

    /** Accepte "O-" (frontend) ou "O_NEGATIF" (backend). */
    public static GroupeSanguin groupe(String valeur) {
        if (valeur == null) return null;
        String v = valeur.trim().toUpperCase();
        for (Map.Entry<GroupeSanguin, String> e : SYMBOLES.entrySet()) {
            if (e.getValue().equals(v) || e.getKey().name().equals(v)) return e.getKey();
        }
        return null;
    }

    public static NiveauUrgence urgence(String valeur) {
        if (valeur == null) return null;
        return switch (valeur.trim().toUpperCase()) {
            case "NORMALE", "NORMAL" -> NiveauUrgence.NORMAL;
            case "URGENTE", "ELEVE" -> NiveauUrgence.ELEVE;
            case "CRITIQUE" -> NiveauUrgence.CRITIQUE;
            default -> null;
        };
    }

    public static String urgence(NiveauUrgence n) {
        if (n == null) return null;
        return switch (n) {
            case NORMAL -> "NORMALE";
            case ELEVE -> "URGENTE";
            case CRITIQUE -> "CRITIQUE";
        };
    }

    /** EN_ATTENTE / EN_COURS -> ACTIVE ; les autres statuts gardent leur nom. */
    public static String statut(StatutDemande s) {
        if (s == null) return null;
        return switch (s.name()) {
            case "EN_ATTENTE", "EN_COURS" -> "ACTIVE";
            default -> s.name();
        };
    }

    /** Accepte "2026-11-30", "2026-11-30T18:00" ou "2026-11-30T17:00:00.000Z". */
    public static LocalDateTime date(String valeur) {
        if (valeur == null || valeur.isBlank()) return null;
        String v = valeur.trim();
        try {
            if (v.length() == 10) return LocalDate.parse(v).atTime(23, 59);
            if (v.endsWith("Z") || v.matches(".*[+-]\\d{2}:\\d{2}$")) {
                return OffsetDateTime.parse(v).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
            }
            return LocalDateTime.parse(v);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static DemandeFront demande(DemandeDon d, String reponse) {
        return demande(d, reponse, null);
    }

    /** fiche null (center-service indisponible) : centre absent, le frontend affiche seulement le numero. */
    public static DemandeFront demande(DemandeDon d, String reponse, CentreClient.Fiche fiche) {
        CentreFront centre = fiche == null ? null : new CentreFront(fiche.id(), fiche.nom(), fiche.adresse(),
                fiche.latitude(), fiche.longitude(), fiche.telephone());
        return new DemandeFront(d.getId(), d.getCentreId(), groupe(d.getGroupeSanguin()), d.getQuantiteRequise(),
                urgence(d.getNiveauUrgence()), statut(d.getStatut()), d.getDateCreation(),
                d.getDateExpiration(), reponse, centre);
    }

    public static DonFront don(Don d) {
        DemandeDon demande = d.getDemande();
        LocalDateTime date = d.getDateDon() != null ? d.getDateDon() : demande.getDateCreation();
        return new DonFront(d.getId(), d.getDonneurId(), demande.getCentreId(), demande.getId(),
                d.getQuantite(), date, d.getStatut().name());
    }

    /** Pas de don quand le donneur a décliné. */
    public static DonFront aucunDon(Long donneurId, DemandeDon demande, LocalDateTime date) {
        return new DonFront(null, donneurId, demande.getCentreId(), demande.getId(), 0, date, "AUCUN");
    }

    /** Le request-service ne connaît que l'id du donneur (le profil complet est dans le donor-service). */
    public static DonneurFront donneur(Long id) {
        return new DonneurFront(id, "Donneur n°" + id, "", "", "", null, null, null, null, null, "INCONNU");
    }
}