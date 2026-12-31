# Image de sauvegarde des bases PostgreSQL [SCRUM-266]
# pg_dump + age (chiffrement) + curl (envoi vers le stockage Blob Azure). Aucun compilateur.
FROM alpine:3.21.3

# apk upgrade : corrige les failles deja resolues dans l'index Alpine (ex. OpenSSL CVE-2026-31789)
RUN apk upgrade --no-cache \
    && apk add --no-cache postgresql16-client age curl ca-certificates \
    && addgroup -S -g 10001 bloodlink && adduser -S -u 10001 -G bloodlink -H -s /sbin/nologin bloodlink

COPY sauvegarder.sh restaurer.sh /usr/local/bin/
RUN chmod 0555 /usr/local/bin/sauvegarder.sh /usr/local/bin/restaurer.sh

# Utilisateur sans droits administrateur (identique aux pods du chart : UID 10001)
USER 10001:10001
WORKDIR /tmp
ENTRYPOINT ["/usr/local/bin/sauvegarder.sh"]
