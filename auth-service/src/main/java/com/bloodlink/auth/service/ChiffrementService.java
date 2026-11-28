package com.bloodlink.auth.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Chiffrement AES-256-GCM des secrets TOTP en base (jamais stockes en clair).
 * Cle : variable d'environnement TOTP_CLE_CHIFFREMENT (32 octets en Base64).
 * En developpement, si elle est absente, une cle est derivee de jwt.secret (avec un avertissement).
 */
@Service
public class ChiffrementService {

    private static final Logger log = LoggerFactory.getLogger(ChiffrementService.class);
    private static final int IV_OCTETS = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey cle;
    private final SecureRandom random = new SecureRandom();

    public ChiffrementService(@Value("${totp.cle-chiffrement:}") String cleBase64,
                              @Value("${jwt.secret}") String jwtSecret) {
        byte[] octets;
        if (cleBase64 == null || cleBase64.isBlank()) {
            log.warn("TOTP_CLE_CHIFFREMENT absente : cle derivee de jwt.secret (acceptable en developpement uniquement)");
            octets = sha256("bloodlink-totp:" + jwtSecret);
        } else {
            octets = Base64.getDecoder().decode(cleBase64.trim());
            if (octets.length != 32) {
                throw new IllegalStateException("TOTP_CLE_CHIFFREMENT doit faire 32 octets (Base64)");
            }
        }
        this.cle = new SecretKeySpec(octets, "AES");
    }

    public String chiffrer(String clair) {
        try {
            byte[] iv = new byte[IV_OCTETS];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, cle, new GCMParameterSpec(TAG_BITS, iv));
            byte[] chiffre = cipher.doFinal(clair.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + chiffre.length)
                    .put(iv).put(chiffre).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Chiffrement impossible", e);
        }
    }

    public String dechiffrer(String texte) {
        try {
            byte[] tout = Base64.getDecoder().decode(texte);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, cle, new GCMParameterSpec(TAG_BITS, tout, 0, IV_OCTETS));
            byte[] clair = cipher.doFinal(tout, IV_OCTETS, tout.length - IV_OCTETS);
            return new String(clair, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Dechiffrement impossible (cle changee ?)", e);
        }
    }

    private static byte[] sha256(String s) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
