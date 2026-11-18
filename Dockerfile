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
FROM eclipse-temurin:${JAVA_VERSION}-jre AS runtime
WORKDIR /app

# Run as a non-root user.
RUN groupadd --system spring && useradd --system --gid spring spring
USER spring:spring

COPY --from=build /workspace/target/app.jar app.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
