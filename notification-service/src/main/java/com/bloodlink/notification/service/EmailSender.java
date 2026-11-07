package com.bloodlink.notification.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Envoi d'email via Spring Mail (SMTP configure par variables d'environnement, Mailtrap en developpement). */
@Component
public class EmailSender {

    private final JavaMailSender mailSender;
    private final String from;
    private final long intervalleMinMs;
    private long dernierEnvoiNanos;

    public EmailSender(JavaMailSender mailSender, @Value("${notification.mail.from}") String from,
                       @Value("${notification.mail.min-interval-ms:0}") long intervalleMinMs) {
        this.mailSender = mailSender;
        this.from = from;
        this.intervalleMinMs = intervalleMinMs;
    }

    /** @throws org.springframework.mail.MailException si le serveur SMTP refuse ou ne repond pas */
    public synchronized void envoyer(String destinataire, String sujet, String texte) {
        attendreIntervalle();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(destinataire);
        message.setSubject(sujet);
        message.setText(texte);
        try {
            mailSender.send(message);
        } finally {
            dernierEnvoiNanos = System.nanoTime();
        }
    }

    /**
     * Espace les envois : Mailtrap (compte gratuit) refuse "Too many emails per second". 0 = pas d'attente.
     * Le consommateur Kafka est un seul thread, l'attente est donc courte et sans effet sur les autres services.
     */
    private void attendreIntervalle() {
        if (intervalleMinMs <= 0 || dernierEnvoiNanos == 0) {
            return;
        }
        long ecouleMs = (System.nanoTime() - dernierEnvoiNanos) / 1_000_000;
        long resteMs = intervalleMinMs - ecouleMs;
        if (resteMs > 0) {
            try {
                Thread.sleep(resteMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
