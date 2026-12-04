# syntax=docker/dockerfile:1

# ==============================================================================
# Stage 1: Build and extract layered JAR
# ==============================================================================
FROM eclipse-temurin:27-jdk-alpine AS builder

WORKDIR /build

COPY registry-service/mvnw .
COPY registry-service/mvnw.cmd .
COPY registry-service/.mvn .mvn
COPY registry-service/pom.xml .

RUN chmod +x mvnw

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw dependency:go-offline -B

COPY registry-service/src src

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw clean package -DskipTests -B && \
    java -Djarmode=tools -jar target/*.jar extract --layers --launcher --destination extracted

# ==============================================================================
# Stage 2: Minimal Runtime Image
# ==============================================================================
FROM eclipse-temurin:27-jre-alpine

RUN apk add --no-cache curl && \
    addgroup -g 1001 -S appuser && \
    adduser -u 1001 -S appuser -G appuser

WORKDIR /app
RUN chown appuser:appuser /app

COPY --from=builder --chown=appuser:appuser /build/extracted/dependencies/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/application/ ./

USER appuser

EXPOSE 8761

ENV JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
