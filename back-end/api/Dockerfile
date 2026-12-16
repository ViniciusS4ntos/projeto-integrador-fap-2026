# syntax=docker/dockerfile:1

# Stage 1 - Build and test
FROM eclipse-temurin:25-jdk AS builder

WORKDIR /app

ENV MAVEN_OPTS="-Xmx768m"

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

RUN sed -i 's/\r$//' mvnw && chmod +x mvnw

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -ntp dependency:go-offline

COPY src/ src/

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -ntp clean verify


# Stage 2 - Runtime
FROM eclipse-temurin:25-jre AS runtime

WORKDIR /app

RUN apt-get update && \
    apt-get install -y --no-install-recommends curl && \
    rm -rf /var/lib/apt/lists/* && \
    groupadd --system fullfast && \
    useradd --system --gid fullfast \
    --no-create-home fullfast

COPY --from=builder --chown=fullfast:fullfast \
    /app/target/api-0.0.1-SNAPSHOT.jar \
    /app/app.jar

ENV SPRING_PROFILES_ACTIVE=prod
ENV SERVER_PORT=8080

USER fullfast

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD curl -fsS "http://127.0.0.1:${SERVER_PORT}/actuator/health" || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70.0", "-jar", "/app/app.jar"]