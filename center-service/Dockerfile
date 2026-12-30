# syntax=docker/dockerfile:1

# ---- Étape 1 : build (Maven + JDK 21, aligné sur java.version=21 du pom) ----
FROM maven:3.9.16-eclipse-temurin-21-noble AS build
WORKDIR /workspace

# Dépendances d'abord : cache Docker conservé tant que le pom ne change pas
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Les tests (Testcontainers) sont exécutés par `./mvnw test` hors image ; on ne les rejoue pas ici
RUN mvn -B -q package -DskipTests

# ---- Étape 2 : runtime (JRE 21 seul, utilisateur non-root) ----
FROM eclipse-temurin:21.0.13_9-jre-noble
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app app
COPY --from=build /workspace/target/center-service-*.jar app.jar
USER app

EXPOSE 8084
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
