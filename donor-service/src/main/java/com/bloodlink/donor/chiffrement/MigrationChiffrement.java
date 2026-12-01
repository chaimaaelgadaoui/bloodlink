package com.bloodlink.donor.chiffrement;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Migration des donnees deja presentes [SCRUM-102], au demarrage du donor-service.
 * Elle se lance AVANT que le service accepte des requetes ou des messages Kafka, et elle est sans danger
 * si on la relance (ce qui est deja chiffre est ignore) :
 *  1. PostgreSQL : les colonnes date / nombre deviennent du texte (Hibernate ne change jamais le type
 *     d'une colonne existante) ;
 *  2. les valeurs encore en clair (sans le prefixe "v1:") sont chiffrees ;
 *  3. les documents encore en clair sur le disque (sans l'en-tete "BLENC1") sont chiffres.
 * Desactivable avec bloodlink.chiffrement.migration=false.
 */
@Component
public class MigrationChiffrement implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(MigrationChiffrement.class);
    private static final String SUFFIXE_TEMPORAIRE = ".chiffrement-tmp";

    /** Colonnes chiffrees et taille minimale du texte chiffre (noms fixes : jamais issus d'une saisie). */
    record Colonne(String table, String nom, int longueur) {}

    static final List<Colonne> COLONNES = List.of(
            new Colonne("donneur", "nom", 2048),
            new Colonne("donneur", "telephone", 512),
            new Colonne("donneur", "date_naissance", 512),
            new Colonne("donneur", "poids", 512),
            new Colonne("donneur", "date_dernier_don", 512),
            new Colonne("document_donneur", "nom_original", 2048));

    private final JdbcTemplate jdbc;
    private final ChiffrementDonnees chiffrement;
    private final Path dossier;
    private final boolean active;

    public MigrationChiffrement(JdbcTemplate jdbc,
                                ChiffrementDonnees chiffrement,
                                @Value("${bloodlink.documents.dossier:uploads/documents}") String dossier,
                                @Value("${bloodlink.chiffrement.migration:true}") boolean active) {
        this.jdbc = jdbc;
        this.chiffrement = chiffrement;
        this.dossier = Paths.get(dossier).toAbsolutePath().normalize();
        this.active = active;
    }

    /** Appele par Spring une fois tous les composants crees, avant le demarrage du serveur web et de Kafka. */
    @Override
    public void afterSingletonsInstantiated() {
        if (!active) {
            log.info("Migration du chiffrement desactivee (bloodlink.chiffrement.migration=false)");
            return;
        }
        adapterColonnes();
        int valeurs = chiffrerDonneesEnClair();
        int fichiers = chiffrerFichiersEnClair();
        if (valeurs > 0 || fichiers > 0) {
            log.info("Migration du chiffrement : {} valeur(s) et {} document(s) chiffres", valeurs, fichiers);
        }
    }

    /** PostgreSQL seulement : date / double precision / varchar trop court -> varchar assez long. */
    void adapterColonnes() {
        if (!estPostgres()) {
            return;
        }
        for (Colonne c : COLONNES) {
            List<Map<String, Object>> infos = jdbc.queryForList(
                    "select data_type, character_maximum_length from information_schema.columns "
                            + "where table_schema = current_schema() and table_name = ? and column_name = ?",
                    c.table(), c.nom());
            if (infos.isEmpty()) {
                continue; // table pas encore creee : Hibernate la creera avec le bon type
            }
            String type = String.valueOf(infos.get(0).get("data_type"));
            Object longueur = infos.get(0).get("character_maximum_length");
            boolean dejaBon = "character varying".equals(type)
                    && longueur instanceof Number n && n.intValue() >= c.longueur();
            if (dejaBon) {
                continue;
            }
            jdbc.execute("alter table " + c.table() + " alter column " + c.nom()
                    + " type varchar(" + c.longueur() + ") using " + c.nom() + "::text");
            log.info("Colonne {}.{} convertie en texte ({} -> varchar({}))", c.table(), c.nom(), type, c.longueur());
        }
    }

    /** Chiffre les valeurs encore en clair. Renvoie le nombre de valeurs chiffrees (0 si deja fait). */
    public int chiffrerDonneesEnClair() {
        int total = 0;
        for (Colonne c : COLONNES) {
            List<Map<String, Object>> lignes = jdbc.queryForList(
                    "select id, " + c.nom() + " as valeur from " + c.table()
                            + " where " + c.nom() + " is not null and " + c.nom() + " not like 'v1:%'");
            for (Map<String, Object> ligne : lignes) {
                jdbc.update("update " + c.table() + " set " + c.nom() + " = ? where id = ?",
                        chiffrement.chiffrer(String.valueOf(ligne.get("valeur"))), ligne.get("id"));
                total++;
            }
        }
        return total;
    }

    /** Chiffre les documents encore en clair sur le disque. Renvoie le nombre de fichiers chiffres. */
    public int chiffrerFichiersEnClair() {
        if (!Files.isDirectory(dossier)) {
            return 0;
        }
        int total = 0;
        try (Stream<Path> fichiers = Files.list(dossier)) {
            for (Path fichier : fichiers.filter(Files::isRegularFile).toList()) {
                if (fichier.getFileName().toString().endsWith(SUFFIXE_TEMPORAIRE)) {
                    continue;
                }
                byte[] contenu = Files.readAllBytes(fichier);
                if (ChiffrementDonnees.estFichierChiffre(contenu)) {
                    continue;
                }
                // Ecriture dans un fichier temporaire puis remplacement : jamais de fichier a moitie ecrit
                Path temporaire = fichier.resolveSibling(fichier.getFileName() + SUFFIXE_TEMPORAIRE);
                Files.write(temporaire, chiffrement.chiffrerFichier(contenu));
                Files.move(temporaire, fichier, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                total++;
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Echec de la migration des documents", e);
        }
        return total;
    }

    private boolean estPostgres() {
        Boolean postgres = jdbc.execute((ConnectionCallback<Boolean>) connexion ->
                connexion.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("postgresql"));
        return Boolean.TRUE.equals(postgres);
    }
}
