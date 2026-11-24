package com.bloodlink.loyalty.service;

import java.security.SecureRandom;
import java.util.Random;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Code a usage unique [SCRUM-82] : format lisible BL-XXXX-XXXX-XXXX, 12 caracteres tires avec SecureRandom
 * dans un alphabet de 31 caracteres sans ambiguite (ni 0, O, 1, I, L), soit environ 59 bits.
 */
@Component
public class CodeGenerator {

    static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    static final Pattern FORMAT = Pattern.compile("^BL-[" + ALPHABET + "]{4}-[" + ALPHABET + "]{4}-[" + ALPHABET + "]{4}$");

    private final Random random;

    public CodeGenerator() {
        this(new SecureRandom());
    }

    CodeGenerator(Random random) {
        this.random = random;
    }

    public String generer() {
        StringBuilder code = new StringBuilder("BL");
        for (int groupe = 0; groupe < 3; groupe++) {
            code.append('-');
            for (int i = 0; i < 4; i++) {
                code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
        }
        return code.toString();
    }

    /** true si le texte a la forme d'un code genere par ce service. */
    public static boolean estValide(String code) {
        return code != null && FORMAT.matcher(code).matches();
    }
}
