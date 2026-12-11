# syntax=docker/dockerfile:1

# ==============================================================================
# Stage 1: Build and extract layered JAR
# ==============================================================================
FROM eclipse-temurin:27-jdk-alpine AS builder

WORKDIR /build

# Copy Maven wrapper and pom.xml first to leverage Docker layer caching
COPY course-service/mvnw .
COPY course-service/mvnw.cmd .
COPY course-service/.mvn .mvn
COPY course-service/pom.xml .

# Ensure mvnw has executable permissions (prevents permission denied errors)
RUN chmod +x mvnw

# Download dependencies using BuildKit cache mount for /root/.m2
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw dependency:go-offline -B

# Copy application source code
COPY course-service/src src

# Build the fat JAR, extract Spring Boot layers, and build a minimal jlink JRE
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw clean package -DskipTests -B && \
    java -Djarmode=tools -jar target/*.jar extract --layers --launcher --destination extracted && \
    jlink \
      --add-modules java.base,java.compiler,java.logging,java.xml,java.sql,java.naming,java.desktop,java.management,java.security.jgss,java.instrument,java.net.http,jdk.net,jdk.unsupported,jdk.crypto.ec,jdk.management \
      --strip-debug \
      --no-man-pages \
      --no-header-files \
      --compress=zip-6 \
      --output /jre-min

# ==============================================================================
# Stage 2: Minimal Alpine + jlink Runtime Image
# ==============================================================================
FROM alpine:3.21

# Install curl in the runtime image so the Docker Compose healthcheck succeeds
RUN apk add --no-cache curl && \
    addgroup -g 1001 -S appuser && \
    adduser -u 1001 -S appuser -G appuser

ENV JAVA_HOME=/opt/jre
ENV PATH="${JAVA_HOME}/bin:${PATH}"

WORKDIR /app
RUN mkdir -p /app/uploads/courses && chown -R appuser:appuser /app /app/uploads/courses

# Copy custom jlink JRE and extracted Spring Boot layers
COPY --from=builder --chown=appuser:appuser /jre-min /opt/jre
COPY --from=builder --chown=appuser:appuser /build/extracted/dependencies/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/application/ ./

USER appuser

EXPOSE 8041

# Container-aware JVM flags + fast startup flags
ENV JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

# Launch via extracted Spring Boot JarLauncher
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
