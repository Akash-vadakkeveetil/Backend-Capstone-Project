# syntax=docker/dockerfile:1
# Build stage: Red Hat OpenJDK 21 image (includes Maven)
FROM registry.redhat.io/ubi9/openjdk-21:latest AS build
WORKDIR /build
COPY --chown=185:0 pom.xml .
COPY --chown=185:0 src ./src
RUN mvn -B -q -DskipTests package

# Runtime stage: Red Hat OpenJDK 21 runtime (JRE only)
FROM registry.redhat.io/ubi9/openjdk-21-runtime:latest
WORKDIR /app
COPY --from=build --chown=185:0 /build/target/bookworm-backend-0.0.1-SNAPSHOT.jar app.jar

# Non-root user (UID 185 is the image's default unprivileged user)
USER 185
EXPOSE 8080

# DB_PASSWORD, JWT_SECRET (and optionally DB_URL, DB_USERNAME, SERVER_ADDRESS)
# must be supplied at run time as environment variables or secrets; none are baked in.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
