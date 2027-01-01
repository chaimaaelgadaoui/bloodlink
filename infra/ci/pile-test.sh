#!/usr/bin/env bash
# Pile BloodLink de TEST pour les tests de sécurité des API [SCRUM-255].
# Vraie pile : PostgreSQL, Kafka et Redis (Docker), config-server, Eureka, auth, donor, request, center, loyalty et passerelle (Java).
# Aucun secret versionné : les clés sont générées à chaque lancement et écrites dans $STACK_DIR/env (jamais commité).
# Prérequis : Docker, JDK 21, jars déjà construits (mvn -DskipTests package dans chaque service).
# Usage : infra/ci/pile-test.sh start | stop      (variable STACK_DIR, défaut /tmp/bloodlink-pile)
set -euo pipefail
RACINE="$(cd "$(dirname "$0")/../.." && pwd)"
STACK_DIR="${STACK_DIR:-/tmp/bloodlink-pile}"
LOGS="$STACK_DIR/logs"

demarrer_java() { # $1 = service, puis variables d'environnement KEY=VAL
  local s="$1"; shift
  # Les descripteurs du shell sont fermés : sinon l'étape CI attendrait la fin des services
  (cd "$RACINE" && env "$@" nohup java -jar "$s"/target/"$s"-*-SNAPSHOT.jar >"$LOGS/$s.log" 2>&1 </dev/null &) >/dev/null 2>&1 </dev/null
}

attendre() { # $1 = nom, $2 = commande de test
  for _ in $(seq 1 90); do eval "$2" >/dev/null 2>&1 && return 0; sleep 2; done
  echo "Timeout : $1" >&2; tail -30 "$LOGS"/*.log >&2 || true; exit 1
}

case "${1:-}" in
start)
  mkdir -p "$LOGS"
  # [RS256] Paire de clés de la pile de test : privée PKCS#8 et publique X.509, en Base64 (format de GenererClesJwt)
  (umask 077; openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$STACK_DIR/jwt.pem" 2>/dev/null)
  JWT_CLE_PRIVEE="$(openssl pkcs8 -topk8 -nocrypt -in "$STACK_DIR/jwt.pem" -outform DER | base64 -w0)"
  JWT_CLE_PUBLIQUE="$(openssl pkey -in "$STACK_DIR/jwt.pem" -pubout -outform DER | base64 -w0)"
  rm -f "$STACK_DIR/jwt.pem"
  TOTP="$(head -c32 /dev/urandom | base64 -w0)"
  DONNEES="$(head -c32 /dev/urandom | base64 -w0)"
  PGPASS="$(head -c18 /dev/urandom | base64 | tr -d '+/=')"
  ADMIN_PASS="Adm1n#$(head -c9 /dev/urandom | base64 | tr -d '+/=')"
  REDIS_PASS="$(head -c18 /dev/urandom | base64 | tr -d '+/=')"
  printf 'export JWT_CLE_PRIVEE=%q\nexport JWT_CLE_PUBLIQUE=%q\nexport ADMIN_EMAIL=admin@bloodlink.test\nexport ADMIN_MOT_DE_PASSE=%q\nexport STACK_LOGS=%q\nexport OTP_CODE=123456\n' \
    "$JWT_CLE_PRIVEE" "$JWT_CLE_PUBLIQUE" "$ADMIN_PASS" "$LOGS" >"$STACK_DIR/env"
  chmod 600 "$STACK_DIR/env"

  docker rm -f bl-postgres bl-kafka bl-redis >/dev/null 2>&1 || true
  # Redis du rate limiting [SCRUM-104] : meme ACL que infra/docker-compose.full.yml (utilisateur gateway seulement)
  docker run -d --name bl-redis -p 127.0.0.1:6379:6379 -e REDIS_GATEWAY_PASSWORD="$REDIS_PASS" redis:7.4-alpine sh -c \
    'umask 077; printf "user default off\nuser gateway on >%s ~request_rate_limiter.* resetchannels -@all +@connection +eval +evalsha +get +setex +time\n" "$REDIS_GATEWAY_PASSWORD" > /tmp/users.acl; exec redis-server --aclfile /tmp/users.acl --save "" --appendonly no' >/dev/null
  docker run -d --name bl-postgres -p 5432:5432 -e POSTGRES_USER=bloodlink -e POSTGRES_PASSWORD="$PGPASS" \
    -v "$RACINE/infra/init-db.sql:/docker-entrypoint-initdb.d/init-db.sql:ro" postgres:16 >/dev/null
  docker run -d --name bl-kafka -p 9092:9092 \
    -e KAFKA_NODE_ID=1 -e KAFKA_PROCESS_ROLES=broker,controller -e KAFKA_CONTROLLER_QUORUM_VOTERS=1@localhost:9093 \
    -e KAFKA_CONTROLLER_LISTENER_NAMES=CONTROLLER -e KAFKA_LISTENERS=PLAINTEXT://:9092,CONTROLLER://:9093 \
    -e KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://localhost:9092 \
    -e KAFKA_LISTENER_SECURITY_PROTOCOL_MAP=PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT \
    -e KAFKA_INTER_BROKER_LISTENER_NAME=PLAINTEXT -e KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR=1 \
    -e KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR=1 -e KAFKA_TRANSACTION_STATE_LOG_MIN_ISR=1 \
    -e KAFKA_AUTO_CREATE_TOPICS_ENABLE=false apache/kafka:3.8.0 >/dev/null
  attendre postgres "docker exec bl-postgres pg_isready -U bloodlink"
  attendre redis "docker exec -e REDISCLI_AUTH=\"\$REDIS_PASS\" bl-redis redis-cli --no-auth-warning --user gateway ping | grep -q PONG"
  attendre kafka "docker exec bl-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list"
  for t in demande-creee donneurs-trouves don-valide points-credites; do
    docker exec bl-kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists \
      --topic "$t" --partitions 3 --replication-factor 1 >/dev/null
  done

  COMMUN=(TZ=Africa/Casablanca POSTGRES_PASSWORD="$PGPASS" DB_USERNAME=bloodlink DB_PASSWORD="$PGPASS"
          SPRING_DATASOURCE_USERNAME=bloodlink SPRING_DATASOURCE_PASSWORD="$PGPASS" JWT_CLE_PUBLIQUE="$JWT_CLE_PUBLIQUE")
  demarrer_java config-server "${COMMUN[@]}"
  demarrer_java eureka-server "${COMMUN[@]}"
  attendre config-server "curl -fs localhost:8888/actuator/health"
  attendre eureka-server "curl -fs localhost:8761/actuator/health"
  demarrer_java auth-service "${COMMUN[@]}" JWT_CLE_PRIVEE="$JWT_CLE_PRIVEE" SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/auth_db \
    TOTP_CLE_CHIFFREMENT="$TOTP" TOTP_OBLIGATOIRE=false OTP_CODE_FIXE=123456 OTP_CODE_FIXE_AUTORISE=true \
    ADMIN_EMAIL=admin@bloodlink.test ADMIN_MOT_DE_PASSE="$ADMIN_PASS"
  demarrer_java donor-service "${COMMUN[@]}" SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/donor_db DONNEES_CLE_CHIFFREMENT="$DONNEES"
  demarrer_java request-service "${COMMUN[@]}"
  demarrer_java center-service "${COMMUN[@]}" DB_URL=jdbc:postgresql://localhost:5432/center_db
  demarrer_java loyalty-service "${COMMUN[@]}" DB_URL=jdbc:postgresql://localhost:5432/loyalty_db
  demarrer_java api-gateway "${COMMUN[@]}" REDIS_HOST=localhost REDIS_PORT=6379 REDIS_GATEWAY_PASSWORD="$REDIS_PASS"
  # Prêt quand les 6 services sont inscrits dans Eureka puis que la passerelle répond
  attendre eureka "[ \$(curl -s localhost:8761/eureka/apps -H 'Accept: application/json' | grep -o '\"app\":\"[A-Z-]*\"' | sort -u | wc -l) -ge 6 ]"
  attendre passerelle "curl -fs localhost:8080/api/public/reserves"
  # La passerelle doit aussi connaitre l'auth-service (sinon 503 au premier login des tests) :
  # cle publique des jetons, route publique servie par l'auth-service a travers la passerelle
  attendre auth-service "curl -fs localhost:8080/api/auth/.well-known/jwks.json"
  echo "Pile prête. Variables : source $STACK_DIR/env"
  ;;
stop)
  pkill -f -- '-SNAPSHOT.jar' || true
  docker rm -f bl-postgres bl-kafka bl-redis >/dev/null 2>&1 || true
  ;;
*) echo "Usage : $0 start|stop" >&2; exit 2 ;;
esac
