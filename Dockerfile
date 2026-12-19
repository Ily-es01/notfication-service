# Image Docker du notification-service (B6)
# Construction : docker build -t notification-service .

# ---------- Étape 1 : compilation avec Maven (JDK 25) ----------
FROM eclipse-temurin:25-jdk AS build
WORKDIR /app

# Le wrapper Maven et le pom d'abord : cette couche reste en cache tant que le pom ne change pas
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw

# Puis le code source, et construction du jar (les tests sont lancés à part, avant le push)
COPY src/ src/
RUN ./mvnw -q -DskipTests package

# ---------- Étape 2 : image d'exécution (JRE 25 seulement, plus légère) ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

# Ne pas lancer l'application en root
RUN useradd --system --uid 1001 spring
COPY --from=build /app/target/*.jar app.jar
USER spring

EXPOSE 8087
# Profil "docker" : le Config Server fournit notification-service-docker.yml
ENV SPRING_PROFILES_ACTIVE=docker
ENTRYPOINT ["java", "-jar", "/app/app.jar"]