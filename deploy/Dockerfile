FROM eclipse-temurin:21-jre-alpine

# Création d'un utilisateur non-root
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app

# Copier le JAR (renommer en app.jar) avant de passer à l'utilisateur non-root
COPY --chown=appuser:appgroup afriklonnya-sfe-backend-1.0.0.jar app.jar

# Passer à l'utilisateur non-root
USER appuser

# Exposer le port sur lequel l'application écoute (80 par défaut)
EXPOSE 80

# Lancer l'application
ENTRYPOINT ["java", "-jar", "app.jar"]
