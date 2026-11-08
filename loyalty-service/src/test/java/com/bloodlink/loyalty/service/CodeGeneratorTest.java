package com.bloodlink.loyalty.service;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CodeGeneratorTest {

    private final CodeGenerator generateur = new CodeGenerator();

    @Test
    void format_BL_XXXX_XXXX_XXXX_sansCaracteresAmbigus() {
        for (int i = 0; i < 1000; i++) {
            String code = generateur.generer();

            assertThat(code).hasSize(17).matches("^BL-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$");
            assertThat(CodeGenerator.estValide(code)).isTrue();
            assertThat(code.substring(3)).doesNotContain("0", "O", "1", "I", "L");
        }
    }

    @Test
    void codesDifferents_surDixMilleTirages() {
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 10000; i++) {
            codes.add(generateur.generer());
        }

        assertThat(codes).hasSize(10000);
    }

    @Test
    void estValide_refuseLesFormatsIncorrects() {
        assertThat(CodeGenerator.estValide(null)).isFalse();
        assertThat(CodeGenerator.estValide("")).isFalse();
        assertThat(CodeGenerator.estValide("BL-ABCD-EFGH-JKM")).isFalse();
        assertThat(CodeGenerator.estValide("XX-ABCD-EFGH-JKMN")).isFalse();
        assertThat(CodeGenerator.estValide("BL-ABCD-EFGH-JKM0")).isFalse();
        assertThat(CodeGenerator.estValide("BL-ABCD-EFGH-JKMN")).isTrue();
    }
}
