# syntax=docker/dockerfile:1

# Overridden in CI from the JAVA_VERSION repository variable.
ARG JAVA_VERSION=25

# --- Build stage -----------------------------------------------------------
FROM eclipse-temurin:${JAVA_VERSION}-jdk AS build
WORKDIR /workspace

# Leverage Docker layer caching: resolve dependencies before copying sources.
COPY mvnw pom.xml ./
COPY .mvn/ .mvn/
RUN ./mvnw -B -ntp dependency:go-offline

COPY src/ src/
RUN ./mvnw -B -ntp clean package -DskipTests \
    && mv target/med-due-backend-*.jar target/app.jar

# --- Runtime stage -----------------------------------------------------------
FROM eclipse-temurin:${JAVA_VERSION}-jre AS runtime-base
WORKDIR /app

# Run as a non-root user.
RUN groupadd --system spring && useradd --system --gid spring spring
USER spring:spring

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# CI packages the exact JAR already verified by Maven and the release script.
FROM runtime-base AS release
COPY dist/*.jar app.jar

# Default target keeps the existing local multi-stage build.
FROM runtime-base AS runtime
COPY --from=build /workspace/target/app.jar app.jar
