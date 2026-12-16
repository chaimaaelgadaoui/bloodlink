package com.bloodlink.donor.chiffrement;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Chiffrement AES-256-GCM des donnees sensibles des donneurs [SCRUM-102].
 * Meme principe que ChiffrementService (secrets TOTP de l'auth-service) :
 * un IV aleatoire de 12 octets different pour chaque valeur, stocke devant le texte chiffre.
 *
 * Cle : variable d'environnement DONNEES_CLE_CHIFFREMENT (32 octets en Base64), jamais dans le code.
 * Si elle est absente ou invalide, le donor-service REFUSE DE DEMARRER (aucune cle de secours).
 */
@Component
public class ChiffrementDonnees {

    /** Marque les valeurs chiffrees en base : sert aussi a la migration (ce qui ne commence pas par v1: est en clair). */
    public static final String PREFIXE = "v1:";

    /** Marque les fichiers chiffres sur le disque (les anciens fichiers en clair n'ont pas cet en-tete). */
    static final byte[] ENTETE_FICHIER = "BLENC1".getBytes(StandardCharsets.US_ASCII);

    private static final int CLE_OCTETS = 32;
    private static final int IV_OCTETS = 12;
    private static final int TAG_BITS = 128;
    private static final int TAG_OCTETS = TAG_BITS / 8;

    private final SecretKey cle;
    private final SecureRandom random = new SecureRandom();

    public ChiffrementDonnees(@Value("${bloodlink.chiffrement.cle:}") String cleBase64) {
        if (cleBase64 == null || cleBase64.isBlank()) {
            throw new IllegalStateException("DONNEES_CLE_CHIFFREMENT absente : le donor-service refuse de demarrer "
                    + "sans cle de chiffrement (32 octets en Base64, voir README)");
        }
        byte[] octets;
        try {
            octets = Base64.getDecoder().decode(cleBase64.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("DONNEES_CLE_CHIFFREMENT invalide : ce n'est pas du Base64");
        }
        if (octets.length != CLE_OCTETS) {
            throw new IllegalStateException("DONNEES_CLE_CHIFFREMENT doit faire 32 octets (AES-256), recu : "
                    + octets.length + " octets");
        }
        this.cle = new SecretKeySpec(octets, "AES");
    }

    /** Texte -> "v1:" + Base64(IV + texte chiffre + tag). null reste null. */
    public String chiffrer(String clair) {
        if (clair == null) {
            return null;
        }
        return PREFIXE + Base64.getEncoder().encodeToString(chiffrerOctets(clair.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * Inverse de chiffrer. Une valeur sans le prefixe "v1:" est une donnee ancienne encore en clair
     * (avant la migration) : elle est rendue telle quelle.
     */
    public String dechiffrer(String valeur) {
        if (valeur == null) {
            return null;
        }
        if (!estChiffre(valeur)) {
            return valeur;
        }
        byte[] tout;
        try {
            tout = Base64.getDecoder().decode(valeur.substring(PREFIXE.length()));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Donnee chiffree invalide (Base64)");
        }
        return new String(dechiffrerOctets(tout), StandardCharsets.UTF_8);
    }

    public static boolean estChiffre(String valeur) {
        return valeur != null && valeur.startsWith(PREFIXE);
    }

    /** Contenu d'un document -> en-tete "BLENC1" + IV + contenu chiffre + tag. */
    public byte[] chiffrerFichier(byte[] contenu) {
        byte[] chiffre = chiffrerOctets(contenu);
        return ByteBuffer.allocate(ENTETE_FICHIER.length + chiffre.length).put(ENTETE_FICHIER).put(chiffre).array();
    }

    /** Inverse de chiffrerFichier. Un fichier sans l'en-tete est un ancien fichier en clair : rendu tel quel. */
    public byte[] dechiffrerFichier(byte[] contenu) {
        if (!estFichierChiffre(contenu)) {
            return contenu;
        }
        return dechiffrerOctets(Arrays.copyOfRange(contenu, ENTETE_FICHIER.length, contenu.length));
    }

    public static boolean estFichierChiffre(byte[] contenu) {
        if (contenu == null || contenu.length < ENTETE_FICHIER.length) {
            return false;
        }
        return Arrays.equals(contenu, 0, ENTETE_FICHIER.length, ENTETE_FICHIER, 0, ENTETE_FICHIER.length);
    }

    private byte[] chiffrerOctets(byte[] clair) {
        try {
            byte[] iv = new byte[IV_OCTETS];
            random.nextBytes(iv); // IV aleatoire, different a chaque chiffrement
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, cle, new GCMParameterSpec(TAG_BITS, iv));
            byte[] chiffre = cipher.doFinal(clair);
            return ByteBuffer.allocate(iv.length + chiffre.length).put(iv).put(chiffre).array();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Echec du chiffrement", e);
        }
    }

    private byte[] dechiffrerOctets(byte[] tout) {
        if (tout.length < IV_OCTETS + TAG_OCTETS) {
            throw new IllegalStateException("Donnee chiffree invalide (trop courte)");
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, cle, new GCMParameterSpec(TAG_BITS, tout, 0, IV_OCTETS));
            return cipher.doFinal(tout, IV_OCTETS, tout.length - IV_OCTETS);
        } catch (AEADBadTagException e) {
            // GCM verifie l'integrite : une donnee modifiee ou une mauvaise cle sont detectees
            throw new IllegalStateException("Donnee chiffree alteree ou mauvaise cle de chiffrement");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Echec du dechiffrement", e);
        }
    }
}
