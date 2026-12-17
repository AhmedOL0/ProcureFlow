# ProcureFlow backend - multi-stage build (Java 25, Maven from the builder image).
# The wrapper is kept for local development, but the image build must not
# download the Maven distribution from Maven Central: that URL has answered
# HTTP 429 under CI load and failed the build before compilation started.
FROM maven:3.10-eclipse-temurin-25@sha256:b4410cb65ff3657c711920266bb61a6aa66604e844a60de1524410bf90c30a3e AS build
WORKDIR /app
COPY pom.xml ./
# Retry: Maven Central has answered HTTP 429 for the parent POM under CI
# load (2026-12-13 images job, passed on rerun). Three attempts with a
# pause cover a transient rate-limit window without hiding real errors.
RUN attempt=0; until mvn -B -q dependency:go-offline; do \
      attempt=$((attempt + 1)); \
      if [ "$attempt" -ge 3 ]; then exit 1; fi; \
      echo "dependency:go-offline attempt $attempt failed (HTTP 429?); retrying in 15s"; \
      sleep 15; \
    done
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:25-jre-alpine@sha256:69c2a26e9894016e274c880fa542956d005b3755f84db765145185e87405bd89
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=build /app/target/procureflow-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
