# Image Docker du donor-service [SCRUM-87]
# Etape 1 : compilation avec Maven (JDK 21)
FROM eclipse-temurin:21.0.13_9-jdk-noble AS build
WORKDIR /build
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
# mvnw peut avoir des fins de ligne Windows (CRLF) : on les retire pour Linux
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src ./src
RUN ./mvnw -q -B package -DskipTests

# Etape 2 : image d'execution legere (JRE 21), sans code source ni Maven
FROM eclipse-temurin:21.0.13_9-jre-noble
WORKDIR /app
# Utilisateur sans droits administrateur (bonne pratique de securite)
RUN groupadd --system bloodlink && useradd --system --gid bloodlink --no-create-home bloodlink && mkdir -p /app/uploads/documents && chown -R bloodlink:bloodlink /app/uploads
COPY --from=build /build/target/*.jar app.jar
USER bloodlink
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]