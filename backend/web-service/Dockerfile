# syntax=docker/dockerfile:1
# Storefront (Spring Boot + Thymeleaf), with its photographs, frames and 3D models in public/.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -Dskip.assets=true dependency:go-offline
COPY public ./public
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache curl && addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# Self-signed certificate so the camera of the virtual try-on works from other devices on the network (https).
RUN keytool -genkeypair -alias cronos -keyalg RSA -keysize 2048 -validity 3650 -storetype PKCS12 \
      -keystore /app/https.p12 -storepass changeit -dname "CN=localhost" -ext "SAN=dns:localhost,ip:127.0.0.1" \
    && chown app:app /app/https.p12
USER app
EXPOSE 8080 8443
ENV PORT=8080 CRONOS_HTTPS_KEYSTORE=/app/https.p12 GATEWAY_URL=http://api-gateway:8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
HEALTHCHECK --interval=15s --timeout=3s --start-period=40s CMD curl -fs http://localhost:8080/ >/dev/null || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
