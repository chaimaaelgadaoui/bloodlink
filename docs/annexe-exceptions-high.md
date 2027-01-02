# Annexe : exceptions HIGH groupées, images et composants de staging [SCRUM-261]

Relevé du 02/01/2027 (Trivy 0.77.0, `trivy image --severity HIGH` sur chaque image de `staging` en v1.0.7, et `trivy k8s` sur `kube-system`). Les lignes du registre de [gestion-vulnerabilites.md](gestion-vulnerabilites.md) (section 4) renvoient à cette annexe : **une exception par image ou composant**, jamais globale.

**Pourquoi des exceptions :** la politique demande de corriger une HIGH sous 7 jours. La mise à jour des images est reportée après le rendu (trop risquée avant la démo) ; les services sont isolés par les NetworkPolicy (14/14 connexions refusées depuis `staging` et depuis `default`) et ne sont pas joignables depuis Internet, sauf via le WAF et le frontend (0 HIGH) : la passerelle `api-gateway` ne reçoit que le trafic filtré par le WAF. Révision le **24/01/2027**, acceptée par la responsable du service (voir la colonne « Acceptée par » du registre) et par Chaimaa.

| Image ou composant | CVE HIGH distinctes |
| --- | --- |
| `bloodlink-api-gateway` | 3 |
| `bloodlink-auth-service` | 7 |
| `bloodlink-center-service` | 6 |
| `bloodlink-config-server` | 2 |
| `bloodlink-donor-service` | 6 |
| `bloodlink-eureka-server` | 3 |
| `bloodlink-loyalty-service` | 6 |
| `bloodlink-matching-service` | 6 |
| `bloodlink-notification-service` | 6 |
| `bloodlink-request-service` | 7 |
| `apache/kafka:3.8.0` | 57 |
| `postgres:16.16 / postgres:16` | 56 |
| `axllent/mailpit:v1.35.1` | 1 |
| `redis:7.4-alpine` | 5 |
| `kube-system` (K3s, configuration) | 6 règles |

**Sans exception (0 HIGH, 0 CRITICAL au 02/01/2027) :** `bloodlink-frontend`, le WAF et `bloodlink-backup` (image de la sauvegarde).

## bloodlink-api-gateway

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `io.jsonwebtoken:jjwt-impl` | CVE-2026-142242 | 0.12.6 | - |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |

## bloodlink-auth-service

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `at.yawk.lz4:lz4-java` | CVE-2026-106451 | 1.11.2 | 1.11.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-108106 | 1.1.10.7 | 1.1.10.9 |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `io.jsonwebtoken:jjwt-impl` | CVE-2026-142242 | 0.12.6 | - |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93451 | 1.1.10.7 | 1.1.10.9 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93452 | 1.1.10.7 | 1.1.10.9 |

## bloodlink-center-service

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `at.yawk.lz4:lz4-java` | CVE-2026-106451 | 1.11.2 | 1.11.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-108106 | 1.1.10.7 | 1.1.10.9 |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93451 | 1.1.10.7 | 1.1.10.9 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93452 | 1.1.10.7 | 1.1.10.9 |

## bloodlink-config-server

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |

## bloodlink-donor-service

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `at.yawk.lz4:lz4-java` | CVE-2026-106451 | 1.11.2 | 1.11.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-108106 | 1.1.10.7 | 1.1.10.9 |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93451 | 1.1.10.7 | 1.1.10.9 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93452 | 1.1.10.7 | 1.1.10.9 |

## bloodlink-eureka-server

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `com.google.guava:guava` | CVE-2026-102554 | 33.0.0-jre | 33.7.2-android |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |

## bloodlink-loyalty-service

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `at.yawk.lz4:lz4-java` | CVE-2026-106451 | 1.11.2 | 1.11.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-108106 | 1.1.10.7 | 1.1.10.9 |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93451 | 1.1.10.7 | 1.1.10.9 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93452 | 1.1.10.7 | 1.1.10.9 |

## bloodlink-matching-service

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `at.yawk.lz4:lz4-java` | CVE-2026-106451 | 1.11.2 | 1.11.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-108106 | 1.1.10.7 | 1.1.10.9 |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93451 | 1.1.10.7 | 1.1.10.9 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93452 | 1.1.10.7 | 1.1.10.9 |

## bloodlink-notification-service

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `at.yawk.lz4:lz4-java` | CVE-2026-106451 | 1.11.2 | 1.11.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-108106 | 1.1.10.7 | 1.1.10.9 |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93451 | 1.1.10.7 | 1.1.10.9 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93452 | 1.1.10.7 | 1.1.10.9 |

## bloodlink-request-service

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `at.yawk.lz4:lz4-java` | CVE-2026-106451 | 1.11.2 | 1.11.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-108106 | 1.1.10.7 | 1.1.10.9 |
| `libc-bin` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `libc6` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `locales` | CVE-2026-136270 | 2.39-0ubuntu8.12 | 2.39-0ubuntu8.13 |
| `io.jsonwebtoken:jjwt-impl` | CVE-2026-142242 | 0.12.6 | - |
| `login` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `passwd` | CVE-2026-150246 | 1:4.13+dfsg1-4ubuntu3.2 | 1:4.13+dfsg1-4ubuntu3.4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93451 | 1.1.10.7 | 1.1.10.9 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93452 | 1.1.10.7 | 1.1.10.9 |

## apache/kafka:3.8.0

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `libcrypto3` | CVE-2024-12797 | 3.3.1-r3 | 3.3.3-r0 |
| `libssl3` | CVE-2024-12797 | 3.3.1-r3 | 3.3.3-r0 |
| `org.eclipse.jetty:jetty-server` | CVE-2024-13009 | 9.4.54.v20240208 | 9.4.57.v20241219 |
| `org.bitbucket.b_c:jose4j` | CVE-2024-29371 | 0.9.4 | 0.9.6 |
| `libexpat` | CVE-2024-45490 | 2.6.2-r0 | 2.6.3-r0 |
| `commons-io:commons-io` | CVE-2024-47554 | 2.11.0 | 2.14.0 |
| `libcrypto3` | CVE-2024-6119 | 3.3.1-r3 | 3.3.2-r0 |
| `libssl3` | CVE-2024-6119 | 3.3.1-r3 | 3.3.2-r0 |
| `com.google.protobuf:protobuf-java` | CVE-2024-7254 | 3.23.4 | 3.25.5, 4.27.5, 4.28.2 |
| `org.lz4:lz4-java` | CVE-2025-12183 | 1.8.0 | 1.8.1 |
| `libcrypto3` | CVE-2025-15467 | 3.3.1-r3 | 3.3.6-r0 |
| `libssl3` | CVE-2025-15467 | 3.3.1-r3 | 3.3.6-r0 |
| `io.netty:netty-handler` | CVE-2025-24970 | 4.1.110.Final | 4.1.118.Final |
| `musl` | CVE-2025-26519 | 1.2.5-r0 | 1.2.5-r1 |
| `musl-utils` | CVE-2025-26519 | 1.2.5-r0 | 1.2.5-r1 |
| `org.apache.kafka:kafka_2.13` | CVE-2025-27818 | 3.8.0 | 3.9.1 |
| `commons-beanutils:commons-beanutils` | CVE-2025-48734 | 1.9.4 | 1.11.0 |
| `libexpat` | CVE-2025-59375 | 2.6.2-r0 | 2.7.2-r0 |
| `libpng` | CVE-2025-64720 | 1.6.43-r0 | 1.6.53-r0 |
| `libpng` | CVE-2025-65018 | 1.6.43-r0 | 1.6.53-r0 |
| `libpng` | CVE-2025-66293 | 1.6.43-r0 | 1.6.53-r0 |
| `org.lz4:lz4-java` | CVE-2025-66566 | 1.8.0 | - |
| `org.codehaus.plexus:plexus-utils` | CVE-2025-67030 | 3.5.1 | 4.0.3, 3.6.1 |
| `libcrypto3` | CVE-2025-69421 | 3.3.1-r3 | 3.3.6-r0 |
| `libssl3` | CVE-2025-69421 | 3.3.1-r3 | 3.3.6-r0 |
| `org.eclipse.jetty:jetty-security` | CVE-2026-10050 | 9.4.54.v20240208 | 9.4.63, 10.0.31, 11.0.31, 12.0.36, 12.1.10 |
| `org.lz4:lz4-java` | CVE-2026-106451 | 1.8.0 | - |
| `musl` | CVE-2026-107891 | 1.2.5-r0 | 1.2.5-r4 |
| `musl-utils` | CVE-2026-107891 | 1.2.5-r0 | 1.2.5-r4 |
| `org.xerial.snappy:snappy-java` | CVE-2026-108106 | 1.1.10.5 | 1.1.10.9 |
| `zlib` | CVE-2026-22184 | 1.3.1-r1 | 1.3.2-r0 |
| `libpng` | CVE-2026-22695 | 1.6.43-r0 | 1.6.54-r0 |
| `libpng` | CVE-2026-22801 | 1.6.43-r0 | 1.6.54-r0 |
| `org.eclipse.jetty:jetty-http` | CVE-2026-2332 | 9.4.54.v20240208 | 12.1.7, 12.0.33, 11.0.29, 10.0.28, 9.4.60 |
| `org.apache.zookeeper:zookeeper` | CVE-2026-24281 | 3.8.4 | 3.8.6, 3.9.5 |
| `org.apache.zookeeper:zookeeper` | CVE-2026-24308 | 3.8.4 | 3.9.5, 3.8.6 |
| `libexpat` | CVE-2026-25210 | 2.6.2-r0 | 2.7.4-r0 |
| `libpng` | CVE-2026-25646 | 1.6.43-r0 | 1.6.55-r0 |
| `libcrypto3` | CVE-2026-28387 | 3.3.1-r3 | 3.3.7-r0 |
| `libssl3` | CVE-2026-28387 | 3.3.1-r3 | 3.3.7-r0 |
| `libcrypto3` | CVE-2026-28388 | 3.3.1-r3 | 3.3.7-r0 |
| `libssl3` | CVE-2026-28388 | 3.3.1-r3 | 3.3.7-r0 |
| `libcrypto3` | CVE-2026-28389 | 3.3.1-r3 | 3.3.7-r0 |
| `libssl3` | CVE-2026-28389 | 3.3.1-r3 | 3.3.7-r0 |
| `libcrypto3` | CVE-2026-28390 | 3.3.1-r3 | 3.3.7-r0 |
| `libssl3` | CVE-2026-28390 | 3.3.1-r3 | 3.3.7-r0 |
| `org.apache.kafka:kafka-clients` | CVE-2026-35554 | 3.8.0 | 3.9.2, 4.0.2, 4.1.2 |
| `musl` | CVE-2026-40200 | 1.2.5-r0 | 1.2.5-r3 |
| `musl-utils` | CVE-2026-40200 | 1.2.5-r0 | 1.2.5-r3 |
| `io.netty:netty-codec` | CVE-2026-42583 | 4.1.110.Final | 4.1.133.Final |
| `io.netty:netty-handler` | CVE-2026-44249 | 4.1.110.Final | 4.2.15.Final, 4.1.135.Final |
| `libexpat` | CVE-2026-45186 | 2.6.2-r0 | 2.8.1-r0 |
| `io.netty:netty-handler` | CVE-2026-45416 | 4.1.110.Final | 4.2.15.Final, 4.1.135.Final |
| `io.netty:netty-handler` | CVE-2026-50010 | 4.1.110.Final | 4.2.15.Final, 4.1.135.Final |
| `com.fasterxml.jackson.core:jackson-databind` | CVE-2026-54512 | 2.16.2 | 2.18.8, 3.1.4, 2.21.4 |
| `com.fasterxml.jackson.core:jackson-databind` | CVE-2026-54513 | 2.16.2 | 2.18.8, 2.21.4, 3.1.4 |
| `org.jline:jline-remote-telnet` | CVE-2026-56740 | 3.25.1 | 4.2.1, 4.0.16, 3.30.14 |
| `org.jline:jline-remote-telnet` | CVE-2026-56741 | 3.25.1 | 4.2.1, 4.0.16, 3.30.14 |
| `io.netty:netty-codec` | CVE-2026-59901 | 4.1.110.Final | 4.1.136.Final |
| `com.fasterxml.jackson.core:jackson-core` | CVE-2026-68494 | 2.16.2 | 2.18.8, 2.21.4 |
| `com.fasterxml.jackson.core:jackson-databind` | CVE-2026-68497 | 2.16.2 | 2.18.10, 2.21.6, 2.22.2 |
| `org.jline:jline-builtins` | CVE-2026-77422 | 3.25.1 | 4.3.1, 3.30.15 |
| `org.jline:jline-builtins` | CVE-2026-77423 | 3.25.1 | 3.30.15, 4.3.1 |
| `com.fasterxml.jackson.core:jackson-core` | CVE-2026-89425 | 2.16.2 | 2.21.7, 2.22.3, 2.18.11 |
| `com.fasterxml.jackson.core:jackson-databind` | CVE-2026-91776 | 2.16.2 | 2.18.11, 2.21.7, 2.22.3 |
| `com.fasterxml.jackson.core:jackson-databind` | CVE-2026-91777 | 2.16.2 | 2.21.7, 2.18.11, 2.22.3 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93451 | 1.1.10.5 | 1.1.10.9 |
| `org.xerial.snappy:snappy-java` | CVE-2026-93452 | 1.1.10.5 | 1.1.10.9 |

## postgres:16.16 / postgres:16

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `stdlib` | CVE-2025-61726 | v1.24.6 | 1.24.12, 1.25.6 |
| `stdlib` | CVE-2025-61729 | v1.24.6 | 1.24.11, 1.25.5 |
| `libncursesw6` | CVE-2025-69720 | 6.5+20250216-2 | - |
| `libtinfo6` | CVE-2025-69720 | 6.5+20250216-2 | - |
| `ncurses-base` | CVE-2025-69720 | 6.5+20250216-2 | - |
| `ncurses-bin` | CVE-2025-69720 | 6.5+20250216-2 | - |
| `stdlib` | CVE-2026-111943 | v1.24.6 | 1.26.10, 1.27.3 |
| `libsqlite3-0` | CVE-2026-119373 | 3.46.1-7+deb13u2 | - |
| `libsqlite3-0` | CVE-2026-119374 | 3.46.1-7+deb13u2 | - |
| `libsqlite3-0` | CVE-2026-119379 | 3.46.1-7+deb13u2 | - |
| `libsqlite3-0` | CVE-2026-119586 | 3.46.1-7+deb13u2 | - |
| `libgssapi-krb5-2` | CVE-2026-137717 | 1.21.3-5+deb13u2 | - |
| `libk5crypto3` | CVE-2026-137717 | 1.21.3-5+deb13u2 | - |
| `libkrb5-3` | CVE-2026-137717 | 1.21.3-5+deb13u2 | - |
| `libkrb5support0` | CVE-2026-137717 | 1.21.3-5+deb13u2 | - |
| `libgssapi-krb5-2` | CVE-2026-144713 | 1.21.3-5+deb13u2 | - |
| `libk5crypto3` | CVE-2026-144713 | 1.21.3-5+deb13u2 | - |
| `libkrb5-3` | CVE-2026-144713 | 1.21.3-5+deb13u2 | - |
| `libkrb5support0` | CVE-2026-144713 | 1.21.3-5+deb13u2 | - |
| `libgssapi-krb5-2` | CVE-2026-144715 | 1.21.3-5+deb13u2 | - |
| `libk5crypto3` | CVE-2026-144715 | 1.21.3-5+deb13u2 | - |
| `libkrb5-3` | CVE-2026-144715 | 1.21.3-5+deb13u2 | - |
| `libkrb5support0` | CVE-2026-144715 | 1.21.3-5+deb13u2 | - |
| `libc-bin` | CVE-2026-146838 | 2.41-12+deb13u6 | - |
| `libc-l10n` | CVE-2026-146838 | 2.41-12+deb13u6 | - |
| `libc6` | CVE-2026-146838 | 2.41-12+deb13u6 | - |
| `locales` | CVE-2026-146838 | 2.41-12+deb13u6 | - |
| `libsqlite3-0` | CVE-2026-154739 | 3.46.1-7+deb13u2 | - |
| `libsqlite3-0` | CVE-2026-154740 | 3.46.1-7+deb13u2 | - |
| `libsqlite3-0` | CVE-2026-159452 | 3.46.1-7+deb13u2 | - |
| `libsystemd-shared` | CVE-2026-16742 | 257.13-1~deb13u1 | - |
| `libsystemd0` | CVE-2026-16742 | 257.13-1~deb13u1 | - |
| `libudev1` | CVE-2026-16742 | 257.13-1~deb13u1 | - |
| `systemd` | CVE-2026-16742 | 257.13-1~deb13u1 | - |
| `dirmngr` | CVE-2026-24882 | 2.4.7-21+deb13u1+b5 | - |
| `gnupg` | CVE-2026-24882 | 2.4.7-21+deb13u1 | - |
| `gnupg-l10n` | CVE-2026-24882 | 2.4.7-21+deb13u1 | - |
| `gpg` | CVE-2026-24882 | 2.4.7-21+deb13u1+b5 | - |
| `gpg-agent` | CVE-2026-24882 | 2.4.7-21+deb13u1+b5 | - |
| `gpgconf` | CVE-2026-24882 | 2.4.7-21+deb13u1+b5 | - |
| `gpgsm` | CVE-2026-24882 | 2.4.7-21+deb13u1+b5 | - |
| `stdlib` | CVE-2026-25679 | v1.24.6 | 1.25.8, 1.26.1 |
| `stdlib` | CVE-2026-27145 | v1.24.6 | 1.25.11, 1.26.4 |
| `stdlib` | CVE-2026-32280 | v1.24.6 | 1.25.9, 1.26.2 |
| `stdlib` | CVE-2026-32281 | v1.24.6 | 1.25.9, 1.26.2 |
| `stdlib` | CVE-2026-32283 | v1.24.6 | 1.25.9, 1.26.2 |
| `stdlib` | CVE-2026-33811 | v1.24.6 | 1.25.10, 1.26.3 |
| `stdlib` | CVE-2026-33814 | v1.24.6 | 1.25.10, 1.26.3 |
| `stdlib` | CVE-2026-33818 | v1.24.6 | 1.25.13, 1.26.6, 1.27.0-rc.3 |
| `stdlib` | CVE-2026-39820 | v1.24.6 | 1.25.10, 1.26.3 |
| `stdlib` | CVE-2026-39821 | v1.24.6 | 1.25.13, 1.26.6, 1.27.0-rc.3 |
| `stdlib` | CVE-2026-39822 | v1.24.6 | 1.25.12, 1.26.5, 1.27.0-rc.2 |
| `stdlib` | CVE-2026-39836 | v1.24.6 | 1.25.10, 1.26.3 |
| `stdlib` | CVE-2026-42499 | v1.24.6 | 1.25.10, 1.26.3 |
| `stdlib` | CVE-2026-42504 | v1.24.6 | 1.25.11, 1.26.4 |
| `libacl1` | CVE-2026-54369 | 2.3.2-2+b1 | - |
| `stdlib` | CVE-2026-56853 | v1.24.6 | 1.25.13, 1.26.6, 1.27.0-rc.3 |
| `stdlib` | CVE-2026-56858 | v1.24.6 | 1.25.13, 1.26.6, 1.27.0-rc.3 |
| `stdlib` | CVE-2026-56859 | v1.24.6 | 1.25.13, 1.26.6, 1.27.0-rc.3 |
| `stdlib` | CVE-2026-56860 | v1.24.6 | 1.25.13, 1.26.6, 1.27.0-rc.3 |
| `stdlib` | CVE-2026-56862 | v1.24.6 | 1.25.13, 1.26.6, 1.27.0-rc.3 |
| `libxml2` | CVE-2026-74860 | 2.12.7+dfsg+really2.9.14-2.1+deb13u3 | - |
| `bsdutils` | CVE-2026-76642 | 1:2.41.5-0+deb13u1 | - |
| `libblkid1` | CVE-2026-76642 | 2.41.5-0+deb13u1 | - |
| `liblastlog2-2` | CVE-2026-76642 | 2.41.5-0+deb13u1 | - |
| `libmount1` | CVE-2026-76642 | 2.41.5-0+deb13u1 | - |
| `libsmartcols1` | CVE-2026-76642 | 2.41.5-0+deb13u1 | - |
| `libuuid1` | CVE-2026-76642 | 2.41.5-0+deb13u1 | - |
| `login` | CVE-2026-76642 | 1:4.16.0-2+really2.41.5-0+deb13u1 | - |
| `mount` | CVE-2026-76642 | 2.41.5-0+deb13u1 | - |
| `util-linux` | CVE-2026-76642 | 2.41.5-0+deb13u1 | - |
| `bsdutils` | CVE-2026-78408 | 1:2.41.5-0+deb13u1 | - |
| `libblkid1` | CVE-2026-78408 | 2.41.5-0+deb13u1 | - |
| `liblastlog2-2` | CVE-2026-78408 | 2.41.5-0+deb13u1 | - |
| `libmount1` | CVE-2026-78408 | 2.41.5-0+deb13u1 | - |
| `libsmartcols1` | CVE-2026-78408 | 2.41.5-0+deb13u1 | - |
| `libuuid1` | CVE-2026-78408 | 2.41.5-0+deb13u1 | - |
| `login` | CVE-2026-78408 | 1:4.16.0-2+really2.41.5-0+deb13u1 | - |
| `mount` | CVE-2026-78408 | 2.41.5-0+deb13u1 | - |
| `util-linux` | CVE-2026-78408 | 2.41.5-0+deb13u1 | - |
| `bsdutils` | CVE-2026-78409 | 1:2.41.5-0+deb13u1 | - |
| `libblkid1` | CVE-2026-78409 | 2.41.5-0+deb13u1 | - |
| `liblastlog2-2` | CVE-2026-78409 | 2.41.5-0+deb13u1 | - |
| `libmount1` | CVE-2026-78409 | 2.41.5-0+deb13u1 | - |
| `libsmartcols1` | CVE-2026-78409 | 2.41.5-0+deb13u1 | - |
| `libuuid1` | CVE-2026-78409 | 2.41.5-0+deb13u1 | - |
| `login` | CVE-2026-78409 | 1:4.16.0-2+really2.41.5-0+deb13u1 | - |
| `mount` | CVE-2026-78409 | 2.41.5-0+deb13u1 | - |
| `util-linux` | CVE-2026-78409 | 2.41.5-0+deb13u1 | - |
| `bsdutils` | CVE-2026-78410 | 1:2.41.5-0+deb13u1 | - |
| `libblkid1` | CVE-2026-78410 | 2.41.5-0+deb13u1 | - |
| `liblastlog2-2` | CVE-2026-78410 | 2.41.5-0+deb13u1 | - |
| `libmount1` | CVE-2026-78410 | 2.41.5-0+deb13u1 | - |
| `libsmartcols1` | CVE-2026-78410 | 2.41.5-0+deb13u1 | - |
| `libuuid1` | CVE-2026-78410 | 2.41.5-0+deb13u1 | - |
| `login` | CVE-2026-78410 | 1:4.16.0-2+really2.41.5-0+deb13u1 | - |
| `mount` | CVE-2026-78410 | 2.41.5-0+deb13u1 | - |
| `util-linux` | CVE-2026-78410 | 2.41.5-0+deb13u1 | - |
| `stdlib` | CVE-2026-78667 | v1.24.6 | 1.26.9, 1.27.2 |
| `stdlib` | CVE-2026-78669 | v1.24.6 | 1.26.9, 1.27.2 |
| `libxml2` | CVE-2026-86138 | 2.12.7+dfsg+really2.9.14-2.1+deb13u3 | - |
| `libxml2` | CVE-2026-86140 | 2.12.7+dfsg+really2.9.14-2.1+deb13u3 | - |
| `libxml2` | CVE-2026-86142 | 2.12.7+dfsg+really2.9.14-2.1+deb13u3 | - |
| `libxml2` | CVE-2026-86143 | 2.12.7+dfsg+really2.9.14-2.1+deb13u3 | - |
| `libxml2` | CVE-2026-86144 | 2.12.7+dfsg+really2.9.14-2.1+deb13u3 | - |
| `dpkg` | CVE-2026-91094 | 1.22.22 | - |
| `libperl5.40` | CVE-2026-9538 | 5.40.1-6+deb13u1 | - |
| `perl` | CVE-2026-9538 | 5.40.1-6+deb13u1 | - |
| `perl-base` | CVE-2026-9538 | 5.40.1-6+deb13u1 | - |
| `perl-modules-5.40` | CVE-2026-9538 | 5.40.1-6+deb13u1 | - |
| `stdlib` | CVE-2026-97031 | v1.24.6 | 1.26.9, 1.27.2 |
| `stdlib` | CVE-2026-97044 | v1.24.6 | 1.26.12, 1.27.5 |
| `stdlib` | CVE-2026-97048 | v1.24.6 | 1.26.12, 1.27.5 |
| `stdlib` | CVE-2026-97049 | v1.24.6 | 1.26.12, 1.27.5 |
| `stdlib` | CVE-2026-97053 | v1.24.6 | 1.26.12, 1.27.5 |

## axllent/mailpit:v1.35.1

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `busybox` | CVE-2026-124747 | 1.38.0-r9 | 1.38.0-r12 |
| `busybox-binsh` | CVE-2026-124747 | 1.38.0-r9 | 1.38.0-r12 |
| `ssl_client` | CVE-2026-124747 | 1.38.0-r9 | 1.38.0-r12 |

## redis:7.4-alpine

| Paquet | CVE | Version installée | Corrigée en |
| --- | --- | --- | --- |
| `libcrypto3` | CVE-2026-107494 | 3.5.9-r0 | 3.5.10-r0 |
| `libssl3` | CVE-2026-107494 | 3.5.9-r0 | 3.5.10-r0 |
| `libcrypto3` | CVE-2026-124709 | 3.5.9-r0 | 3.5.9-r2 |
| `libssl3` | CVE-2026-124709 | 3.5.9-r0 | 3.5.9-r2 |
| `busybox` | CVE-2026-124747 | 1.37.0-r20 | 1.37.0-r24 |
| `busybox-binsh` | CVE-2026-124747 | 1.37.0-r20 | 1.37.0-r24 |
| `ssl_client` | CVE-2026-124747 | 1.37.0-r20 | 1.37.0-r24 |
| `busybox` | CVE-2026-140044 | 1.37.0-r20 | 1.37.0-r21 |
| `busybox-binsh` | CVE-2026-140044 | 1.37.0-r20 | 1.37.0-r21 |
| `ssl_client` | CVE-2026-140044 | 1.37.0-r20 | 1.37.0-r21 |
| `busybox` | CVE-2026-38754 | 1.37.0-r20 | 1.37.0-r22 |
| `busybox-binsh` | CVE-2026-38754 | 1.37.0-r20 | 1.37.0-r22 |
| `ssl_client` | CVE-2026-38754 | 1.37.0-r20 | 1.37.0-r22 |

## kube-system (composants K3s, configuration)

| Ressource | Règle | Titre |
| --- | --- | --- |
| `DaemonSet/svclb-traefik-0d1130c6` | KSV-0014 | Root file system is not read-only |
| `DaemonSet/svclb-traefik-0d1130c6` | KSV-0024 | Access to host ports |
| `Deployment/coredns` | KSV-0118 | Default security context configured |
| `Deployment/local-path-provisioner` | KSV-0014 | Root file system is not read-only |
| `Deployment/local-path-provisioner` | KSV-0118 | Default security context configured |
| `Deployment/metrics-server` | KSV-0118 | Default security context configured |
