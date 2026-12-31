# Image Docker de l'auth-service [SCRUM-250] : meme modele que SCRUM-87
# Etape 1 : compilation avec Maven (JDK 21)
FROM eclipse-temurin:24.0.2_12-jdk-noble AS build
WORKDIR /build
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# mvnw peut avoir des fins de ligne Windows (CRLF) : on les retire pour Linux
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src ./src
RUN ./mvnw -q -B package -DskipTests

# Etape 2 : image d'execution legere (JRE 21), sans code source ni Maven
FROM eclipse-temurin:24.0.2_12-jre-noble
WORKDIR /app
# Heure du Maroc : les codes OTP (5 min) et les dates des logs sont a la bonne heure
ENV TZ=Africa/Casablanca
# Utilisateur sans droits administrateur (bonne pratique de securite)
RUN groupadd --system bloodlink && useradd --system --gid bloodlink --no-create-home bloodlink
COPY --from=build /build/target/*.jar app.jar
USER bloodlink
EXPOSE 8087
ENTRYPOINT ["java", "-jar", "/app/app.jar"]