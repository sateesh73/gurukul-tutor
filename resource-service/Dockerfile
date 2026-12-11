# syntax=docker/dockerfile:1

# ==============================================================================
# Stage 1: Build and extract layered JAR
# ==============================================================================
FROM eclipse-temurin:27-jdk-alpine AS builder

WORKDIR /build

COPY resource-service/mvnw .
COPY resource-service/mvnw.cmd .
COPY resource-service/.mvn .mvn
COPY resource-service/pom.xml .

RUN chmod +x mvnw

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw dependency:go-offline -B

COPY resource-service/src src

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

RUN apk add --no-cache curl && \
    addgroup -g 1001 -S appuser && \
    adduser -u 1001 -S appuser -G appuser

ENV JAVA_HOME=/opt/jre
ENV PATH="${JAVA_HOME}/bin:${PATH}"

WORKDIR /app
RUN chown appuser:appuser /app

COPY --from=builder --chown=appuser:appuser /jre-min /opt/jre
COPY --from=builder --chown=appuser:appuser /build/extracted/dependencies/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/spring-boot-loader/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/snapshot-dependencies/ ./
COPY --from=builder --chown=appuser:appuser /build/extracted/application/ ./

USER appuser

EXPOSE 8044

ENV JAVA_TOOL_OPTIONS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
