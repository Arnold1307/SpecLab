# Stage 1: Build & Dependencies
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /app

# Cache maven wrapper & pom dependencies
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw -q -DskipContractTests dependency:go-offline -B

# Copy source and build artifact
COPY src/ ./src/
RUN ./mvnw -q -DskipContractTests -Dmaven.test.skip=true package -B

# Stage 2: Runtime
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

# Create unprivileged service user
RUN addgroup -g 10001 -S appgroup && \
    adduser -u 10001 -S appuser -G appgroup

# Alle OS-Pakete auf den aktuellen Stand bringen (behebt Trivy-Funde in busybox/ssl_client und openssl),
# danach wget für den Actuator-Healthcheck installieren
RUN apk upgrade --no-cache && \
    apk add --no-cache wget

COPY --from=build --chown=appuser:appgroup /app/target/speclab-0.1.1.jar app.jar

USER appuser:appgroup
EXPOSE 8080
ENTRYPOINT ["java", "-Djava.security.egd=file:/dev/urandom", "-jar", "app.jar"]
