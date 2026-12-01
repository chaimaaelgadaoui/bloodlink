package com.bloodlink.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** [SCRUM-88] PR de demonstration : ce test echoue expres pour montrer que la fusion est bloquee. */
class DemoPipelineTest {

    @Test
    void testVolontairementCasse() {
        assertEquals(3, 1 + 1, "Test casse expres pour la demo du pipeline");
    }
}
