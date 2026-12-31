# Stage 1: Build & Dependencies
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app

# Cache maven wrapper & pom dependencies
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY libs ./libs
RUN ./mvnw -q dependency:go-offline -B

# Copy source and build artifact
COPY src/ ./src/
RUN ./mvnw -q -DskipTests package -B

# Stage 2: Runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Create unprivileged service user
RUN addgroup -g 10001 -S appgroup && \
    adduser -u 10001 -S appuser -G appgroup

# Install wget for Actuator healthcheck
RUN apk add --no-cache wget

COPY --from=build --chown=appuser:appgroup /app/target/speclab-0.1.0.jar app.jar

USER appuser:appgroup
EXPOSE 8080
ENTRYPOINT ["java", "-Djava.security.egd=file:/dev/urandom", "-jar", "app.jar"]
