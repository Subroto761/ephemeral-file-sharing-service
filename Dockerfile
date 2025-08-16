# D:\Project\Dockerfile (I Swear This Is The One)

# Stage 1: Build the app
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY . .
RUN mvn clean package

# Stage 2: Run the app
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

# Create a non-root user
RUN groupadd -r appuser && useradd --no-log-init -r -g appuser appuser

# Copy the JAR with the CORRECT name and set ownership
COPY --from=build --chown=appuser:appuser /app/target/filesharing-1.0-SNAPSHOT.jar app.jar

# Switch to the non-root user
USER appuser

EXPOSE 7070
CMD ["java", "-jar", "app.jar"]