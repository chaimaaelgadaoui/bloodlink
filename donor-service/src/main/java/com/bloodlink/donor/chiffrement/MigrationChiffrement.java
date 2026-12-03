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
import java.util.Optional;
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
    private static final String TABLE_DONNEUR = "donneur";
    private static final String TABLE_DOCUMENT = "document_donneur";

    /**
     * Une colonne chiffree, avec ses 3 requetes SQL ECRITES EN ENTIER (aucun morceau assemble a l'execution) :
     * les noms de table et de colonne ne peuvent pas etre des parametres "?", donc on ne les colle jamais
     * dans une requete au moment de l'execution. Aucune injection SQL possible [SCRUM-102, alerte Sonar S2077].
     * MigrationChiffrementRequetesTest verifie que chaque requete vise bien sa table et sa colonne.
     */
    record Colonne(String table, String nom, int longueur,
                   String sqlConversion, String sqlValeursEnClair, String sqlMiseAJour) {}

    static final List<Colonne> COLONNES = List.of(
            new Colonne(TABLE_DONNEUR, "nom", 2048,
                    "alter table donneur alter column nom type varchar(2048) using nom::text",
                    "select id, nom as valeur from donneur where nom is not null and nom not like 'v1:%'",
                    "update donneur set nom = ? where id = ?"),
            new Colonne(TABLE_DONNEUR, "telephone", 512,
                    "alter table donneur alter column telephone type varchar(512) using telephone::text",
                    "select id, telephone as valeur from donneur where telephone is not null and telephone not like 'v1:%'",
                    "update donneur set telephone = ? where id = ?"),
            new Colonne(TABLE_DONNEUR, "date_naissance", 512,
                    "alter table donneur alter column date_naissance type varchar(512) using date_naissance::text",
                    "select id, date_naissance as valeur from donneur where date_naissance is not null and date_naissance not like 'v1:%'",
                    "update donneur set date_naissance = ? where id = ?"),
            new Colonne(TABLE_DONNEUR, "poids", 512,
                    "alter table donneur alter column poids type varchar(512) using poids::text",
                    "select id, poids as valeur from donneur where poids is not null and poids not like 'v1:%'",
                    "update donneur set poids = ? where id = ?"),
            new Colonne(TABLE_DONNEUR, "date_dernier_don", 512,
                    "alter table donneur alter column date_dernier_don type varchar(512) using date_dernier_don::text",
                    "select id, date_dernier_don as valeur from donneur where date_dernier_don is not null and date_dernier_don not like 'v1:%'",
                    "update donneur set date_dernier_don = ? where id = ?"),
            new Colonne(TABLE_DOCUMENT, "nom_original", 2048,
                    "alter table document_donneur alter column nom_original type varchar(2048) using nom_original::text",
                    "select id, nom_original as valeur from document_donneur where nom_original is not null and nom_original not like 'v1:%'",
                    "update document_donneur set nom_original = ? where id = ?"));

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
            Optional<String> typeActuel = typeAConvertir(c);
            if (typeActuel.isPresent()) {
                jdbc.execute(c.sqlConversion());
                log.info("Colonne {}.{} convertie en texte ({} -> varchar({}))",
                        c.table(), c.nom(), typeActuel.get(), c.longueur());
            }
        }
    }

    /**
     * Type actuel de la colonne s'il faut la convertir ; vide si elle est deja en texte assez long,
     * ou si la table n'existe pas encore (Hibernate la creera directement avec le bon type).
     */
    private Optional<String> typeAConvertir(Colonne c) {
        List<Map<String, Object>> infos = jdbc.queryForList(
                "select data_type, character_maximum_length from information_schema.columns "
                        + "where table_schema = current_schema() and table_name = ? and column_name = ?",
                c.table(), c.nom());
        if (infos.isEmpty()) {
            return Optional.empty();
        }
        String type = String.valueOf(infos.get(0).get("data_type"));
        Object longueur = infos.get(0).get("character_maximum_length");
        boolean dejaBon = "character varying".equals(type)
                && longueur instanceof Number n && n.intValue() >= c.longueur();
        return dejaBon ? Optional.empty() : Optional.of(type);
    }

    /** Chiffre les valeurs encore en clair. Renvoie le nombre de valeurs chiffrees (0 si deja fait). */
    public int chiffrerDonneesEnClair() {
        int total = 0;
        for (Colonne c : COLONNES) {
            List<Map<String, Object>> lignes = jdbc.queryForList(c.sqlValeursEnClair());
            for (Map<String, Object> ligne : lignes) {
                jdbc.update(c.sqlMiseAJour(),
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
                if (chiffrerSiEnClair(fichier)) {
                    total++;
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Echec de la migration des documents", e);
        }
        return total;
    }

    /** Chiffre un document s'il est encore en clair. Renvoie true s'il a ete chiffre. */
    private boolean chiffrerSiEnClair(Path fichier) throws IOException {
        if (fichier.getFileName().toString().endsWith(SUFFIXE_TEMPORAIRE)) {
            return false;
        }
        byte[] contenu = Files.readAllBytes(fichier);
        if (ChiffrementDonnees.estFichierChiffre(contenu)) {
            return false;
        }
        // Ecriture dans un fichier temporaire puis remplacement : jamais de fichier a moitie ecrit
        Path temporaire = fichier.resolveSibling(fichier.getFileName() + SUFFIXE_TEMPORAIRE);
        Files.write(temporaire, chiffrement.chiffrerFichier(contenu));
        Files.move(temporaire, fichier, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        return true;
    }

    private boolean estPostgres() {
        Boolean postgres = jdbc.execute((ConnectionCallback<Boolean>) connexion ->
                connexion.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("postgresql"));
        return Boolean.TRUE.equals(postgres);
    }
}
