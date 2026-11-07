package com.bloodlink.notification.service;

import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class EmailSenderTest {

    @Test
    void intervalleMinimum_espaceLesEnvois() {
        JavaMailSender javaMailSender = mock(JavaMailSender.class);
        EmailSender sender = new EmailSender(javaMailSender, "test@bloodlink.local", 300);

        long debut = System.nanoTime();
        sender.envoyer("a@example.com", "sujet", "texte");
        sender.envoyer("b@example.com", "sujet", "texte");
        long dureeMs = (System.nanoTime() - debut) / 1_000_000;

        verify(javaMailSender, times(2)).send(any(SimpleMailMessage.class));
        assertThat(dureeMs).isGreaterThanOrEqualTo(290);
    }

    @Test
    void intervalleZero_neFaitAucuneAttente() {
        JavaMailSender javaMailSender = mock(JavaMailSender.class);
        EmailSender sender = new EmailSender(javaMailSender, "test@bloodlink.local", 0);

        long debut = System.nanoTime();
        sender.envoyer("a@example.com", "sujet", "texte");
        sender.envoyer("b@example.com", "sujet", "texte");
        long dureeMs = (System.nanoTime() - debut) / 1_000_000;

        assertThat(dureeMs).isLessThan(250);
    }
}
