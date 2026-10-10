# ---- Build stage: compile and package a single runnable JAR ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
# Download dependencies first so they are cached between builds
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---- Runtime stage: small JRE image, non-root user ----
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN groupadd -r app && useradd --no-log-init -r -g app app \
    && mkdir -p /app/uploads && chown app:app /app/uploads
COPY --from=build --chown=app:app /src/target/filesharing.jar app.jar
USER app

ENV PORT=7070 UPLOAD_DIR=/app/uploads FILE_TTL_HOURS=24 MAX_UPLOAD_MB=100
EXPOSE 7070
CMD ["java", "-jar", "app.jar"]
