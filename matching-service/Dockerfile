# syntax=docker/dockerfile:1

# ---- Etape 1 : build (Maven + JDK 21, aligne sur java.version=21 du pom) ----
FROM maven:3.9.16-eclipse-temurin-21-noble AS build
WORKDIR /workspace

# Dependances d'abord : cache Docker conserve tant que le pom ne change pas
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline

COPY src ./src
# Les tests sont executes par `./mvnw test` (et la CI) hors image ; on ne les rejoue pas ici
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests

# ---- Etape 2 : runtime (JRE 21 seul, utilisateur non-root) ----
FROM eclipse-temurin:21.0.13_9-jre-noble
WORKDIR /app
# Heure du Maroc : evite le decalage d'une heure sur les dates d'expiration
ENV TZ=Africa/Casablanca

RUN groupadd --system app && useradd --system --gid app app
COPY --from=build /workspace/target/matching-service-*.jar app.jar
USER app

EXPOSE 8083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]