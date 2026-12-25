package com.bloodlink.auth.outils;

import java.io.IOException;
import java.io.PrintStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * [RS256] Genere les cles des jetons et les ecrit dans infra/.env, SANS LES AFFICHER.
 * Outil en ligne de commande (JDK 21 seul, aucune dependance) lance depuis la racine du depot :
 *
 *   java auth-service/src/main/java/com/bloodlink/auth/outils/GenererClesJwt.java infra/.env
 *   java auth-service/src/main/java/com/bloodlink/auth/outils/GenererClesJwt.java infra/.env --remplacer
 *
 * - JWT_CLE_PRIVEE   : cle privee RSA 3072 bits (PKCS#8, Base64), pour l'auth-service uniquement ;
 * - JWT_CLE_PUBLIQUE : cle publique correspondante (X.509, Base64), pour la gateway et le request-service ;
 * - des cles deja presentes ne sont remplacees qu'avec --remplacer (tout le monde est alors deconnecte) ;
 * - TOTP_CLE_CHIFFREMENT : creee seulement si elle est absente, JAMAIS remplacee (sinon les secrets 2FA
 *   deja enregistres deviendraient illisibles) ;
 * - l'ancienne ligne JWT_SECRET n'est pas touchee (encore utile aux branches pas encore passees en RS256).
 * Seuls le kid (empreinte publique, non secrete) et les noms des variables sont affiches.
 */
public final class GenererClesJwt {

    static final int TAILLE_RSA = 3072;
    /** Un seul generateur d'aleas, cree une fois et reutilise (recommandation de securite). */
    private static final SecureRandom HASARD = new SecureRandom();
    static final String USAGE = "Usage : java " + "auth-service/src/main/java/com/bloodlink/auth/outils/GenererClesJwt.java"
            + " infra/.env [--remplacer]";

    private GenererClesJwt() {
    }

    // Outil en ligne de commande : ecrire dans la console est voulu (pas de logger ici).
    @SuppressWarnings("java:S106")
    public static void main(String[] args) {
        System.exit(lancer(args, System.out, System.err));
    }

    /** Point d'entree testable : 0 = succes, 1 = fichier introuvable ou erreur, 2 = mauvais arguments. */
    static int lancer(String[] args, PrintStream sortie, PrintStream erreurs) {
        boolean remplacer = args.length == 2 && "--remplacer".equals(args[1]);
        if (args.length < 1 || args.length > 2 || (args.length == 2 && !remplacer)) {
            erreurs.println(USAGE);
            return 2;
        }
        Path env = Path.of(args[0]);
        try {
            List<String> faits = executer(env, remplacer);
            sortie.println("OK : " + env + " mis a jour (aucune cle affichee)");
            faits.forEach(f -> sortie.println(" - " + f));
            return 0;
        } catch (NoSuchFileException e) {
            erreurs.println("STOP : " + env + " introuvable (copier d'abord infra/.env.example vers infra/.env)");
            return 1;
        } catch (IOException | GeneralSecurityException e) {
            // jamais le contenu du fichier dans le message
            erreurs.println("STOP : generation impossible (" + e.getClass().getSimpleName() + ")");
            return 1;
        }
    }

    /** Met a jour le fichier .env et renvoie la liste de ce qui a ete fait (sans aucune valeur secrete). */
    static List<String> executer(Path env, boolean remplacer) throws IOException, GeneralSecurityException {
        String contenu = Files.readString(env, StandardCharsets.UTF_8);
        String finLigne = contenu.contains("\r\n") ? "\r\n" : "\n";
        List<String> lignes = new ArrayList<>(Arrays.asList(contenu.split("\r?\n", -1)));
        if (!lignes.isEmpty() && lignes.get(lignes.size() - 1).isEmpty()) {
            lignes.remove(lignes.size() - 1);
        }
        List<String> faits = new ArrayList<>();

        boolean clesPresentes = !valeur(lignes, "JWT_CLE_PRIVEE").isEmpty() && !valeur(lignes, "JWT_CLE_PUBLIQUE").isEmpty();
        if (!clesPresentes || remplacer) {
            KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
            generateur.initialize(TAILLE_RSA, HASARD);
            KeyPair paire = generateur.generateKeyPair();
            definir(lignes, "JWT_CLE_PRIVEE", Base64.getEncoder().encodeToString(paire.getPrivate().getEncoded()));
            definir(lignes, "JWT_CLE_PUBLIQUE", Base64.getEncoder().encodeToString(paire.getPublic().getEncoded()));
            faits.add("JWT_CLE_PRIVEE et JWT_CLE_PUBLIQUE ecrites (RSA " + TAILLE_RSA + " bits, kid = "
                    + kid((RSAPublicKey) paire.getPublic()) + ")");
        } else {
            faits.add("JWT_CLE_PRIVEE et JWT_CLE_PUBLIQUE deja presentes : inchangees (--remplacer pour en creer de nouvelles)");
        }

        if (valeur(lignes, "TOTP_CLE_CHIFFREMENT").isEmpty()) {
            byte[] cle = new byte[32];
            HASARD.nextBytes(cle);
            definir(lignes, "TOTP_CLE_CHIFFREMENT", Base64.getEncoder().encodeToString(cle));
            faits.add("TOTP_CLE_CHIFFREMENT creee (elle etait absente)");
        } else {
            faits.add("TOTP_CLE_CHIFFREMENT deja presente : inchangee");
        }
        if (!valeur(lignes, "JWT_SECRET").isEmpty()) {
            faits.add("JWT_SECRET laissee en place (inutile en RS256, a retirer apres la migration)");
        }

        // Ecriture atomique : fichier temporaire a cote, puis remplacement
        Path temporaire = env.resolveSibling(env.getFileName() + ".tmp");
        Files.writeString(temporaire, String.join(finLigne, lignes) + finLigne, StandardCharsets.UTF_8);
        try {
            Files.move(temporaire, env, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporaire, env, StandardCopyOption.REPLACE_EXISTING);
        }
        return faits;
    }

    /** Valeur d'une variable (vide si absente ou sans valeur). */
    static String valeur(List<String> lignes, String nom) {
        for (String l : lignes) {
            if (l.startsWith(nom + "=")) {
                return l.substring(nom.length() + 1).trim();
            }
        }
        return "";
    }

    /** Remplace la ligne de la variable, ou l'ajoute a la fin. */
    private static void definir(List<String> lignes, String nom, String valeur) {
        for (int i = 0; i < lignes.size(); i++) {
            if (lignes.get(i).startsWith(nom + "=")) {
                lignes.set(i, nom + "=" + valeur);
                return;
            }
        }
        lignes.add(nom + "=" + valeur);
    }

    /** Empreinte RFC 7638 : le meme kid que celui des services (pas de dependance : outil autonome). */
    static String kid(RSAPublicKey cle) throws GeneralSecurityException {
        String json = "{\"e\":\"" + b64u(cle.getPublicExponent()) + "\",\"kty\":\"RSA\",\"n\":\"" + b64u(cle.getModulus()) + "\"}";
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static String b64u(BigInteger v) {
        byte[] o = v.toByteArray();
        if (o.length > 1 && o[0] == 0) {
            o = Arrays.copyOfRange(o, 1, o.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(o);
    }
}
