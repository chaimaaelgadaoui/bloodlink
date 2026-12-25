import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
 *
 *   java infra/GenererClesJwt.java infra/.env              (ne touche pas a des cles deja presentes)
 *   java infra/GenererClesJwt.java infra/.env --remplacer  (nouvelle paire : tout le monde est deconnecte)
 *
 * - JWT_CLE_PRIVEE   : cle privee RSA 3072 bits (PKCS#8, Base64), pour l'auth-service uniquement ;
 * - JWT_CLE_PUBLIQUE : cle publique correspondante (X.509, Base64), pour la gateway et le request-service ;
 * - TOTP_CLE_CHIFFREMENT : creee seulement si elle est absente (jamais remplacee : la changer
 *   rendrait illisibles les secrets 2FA deja enregistres) ;
 * - l'ancienne ligne JWT_SECRET (HS256) n'est pas touchee : elle sert encore aux branches pas encore
 *   passees en RS256 ; on pourra la retirer de .env une fois la migration terminee.
 * Seuls le kid (empreinte publique, non secrete) et les noms des variables sont affiches.
 * Aucune dependance : JDK 21 seulement (lancement direct d'un fichier source).
 */
public class GenererClesJwt {

    private static final int TAILLE_RSA = 3072;

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || (args.length == 2 && !"--remplacer".equals(args[1]))) {
            System.err.println("Usage : java infra/GenererClesJwt.java infra/.env [--remplacer]");
            System.exit(2);
        }
        Path env = Path.of(args[0]);
        boolean remplacer = args.length == 2;
        if (!Files.exists(env)) {
            System.err.println("STOP : " + env + " introuvable (copier d'abord infra/.env.example vers infra/.env)");
            System.exit(1);
        }

        String contenu = Files.readString(env, StandardCharsets.UTF_8);
        String finLigne = contenu.contains("\r\n") ? "\r\n" : "\n";
        List<String> lignes = new ArrayList<>(Arrays.asList(contenu.split("\r?\n", -1)));
        if (!lignes.isEmpty() && lignes.get(lignes.size() - 1).isEmpty()) {
            lignes.remove(lignes.size() - 1);
        }

        boolean clesPresentes = !valeur(lignes, "JWT_CLE_PRIVEE").isEmpty() && !valeur(lignes, "JWT_CLE_PUBLIQUE").isEmpty();
        List<String> changements = new ArrayList<>();

        if (!clesPresentes || remplacer) {
            KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
            generateur.initialize(TAILLE_RSA, SecureRandom.getInstanceStrong());
            KeyPair paire = generateur.generateKeyPair();
            definir(lignes, "JWT_CLE_PRIVEE", Base64.getEncoder().encodeToString(paire.getPrivate().getEncoded()));
            definir(lignes, "JWT_CLE_PUBLIQUE", Base64.getEncoder().encodeToString(paire.getPublic().getEncoded()));
            changements.add("JWT_CLE_PRIVEE et JWT_CLE_PUBLIQUE ecrites (RSA " + TAILLE_RSA + " bits, kid = "
                    + kid((RSAPublicKey) paire.getPublic()) + ")");
        } else {
            changements.add("JWT_CLE_PRIVEE et JWT_CLE_PUBLIQUE deja presentes : inchangees (--remplacer pour en creer de nouvelles)");
        }

        if (valeur(lignes, "TOTP_CLE_CHIFFREMENT").isEmpty()) {
            byte[] cle = new byte[32];
            SecureRandom.getInstanceStrong().nextBytes(cle);
            definir(lignes, "TOTP_CLE_CHIFFREMENT", Base64.getEncoder().encodeToString(cle));
            changements.add("TOTP_CLE_CHIFFREMENT creee (elle etait absente)");
        } else {
            changements.add("TOTP_CLE_CHIFFREMENT deja presente : inchangee");
        }

        if (!valeur(lignes, "JWT_SECRET").isEmpty()) {
            changements.add("JWT_SECRET laissee en place (inutile en RS256, a retirer apres la migration)");
        }

        // Ecriture atomique : fichier temporaire a cote, puis remplacement
        Path temporaire = env.resolveSibling(env.getFileName() + ".tmp");
        Files.writeString(temporaire, String.join(finLigne, lignes) + finLigne, StandardCharsets.UTF_8);
        try {
            Files.move(temporaire, env, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(temporaire, env, StandardCopyOption.REPLACE_EXISTING);
        }

        System.out.println("OK : " + env + " mis a jour (aucune cle affichee)");
        changements.forEach(c -> System.out.println(" - " + c));
    }

    /** Valeur d'une variable (vide si absente ou sans valeur). */
    private static String valeur(List<String> lignes, String nom) {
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

    /** Empreinte RFC 7638 : meme kid que celui calcule par les services. */
    private static String kid(RSAPublicKey cle) throws Exception {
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
