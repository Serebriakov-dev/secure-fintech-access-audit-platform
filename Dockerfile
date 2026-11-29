# syntax=docker/dockerfile:1.7
FROM eclipse-temurin:25-jdk AS build

WORKDIR /workspace
COPY . .
RUN ./mvnw --batch-mode --no-transfer-progress \
    -DskipTests package

FROM eclipse-temurin:25-jre AS runtime

ARG SERVICE_MODULE
ARG BUILD_DATE="unknown"
ARG VERSION="0.1.0-SNAPSHOT"
ARG VCS_REF="unknown"

LABEL org.opencontainers.image.title="${SERVICE_MODULE}" \
      org.opencontainers.image.description="Secure FinTech Access and Audit Platform service" \
      org.opencontainers.image.created="${BUILD_DATE}" \
      org.opencontainers.image.version="${VERSION}" \
      org.opencontainers.image.revision="${VCS_REF}" \
      org.opencontainers.image.source="https://github.com/Serebriakov-dev/secure-fintech-access-audit-platform"

WORKDIR /app
COPY --from=build --chown=10001:10001 \
    /workspace/${SERVICE_MODULE}/target/${SERVICE_MODULE}-0.1.0-SNAPSHOT.jar \
    /app/application.jar

USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/application.jar"]
