# syntax=docker/dockerfile:1.7

FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace

COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw \
    && ./mvnw -B -DskipTests dependency:go-offline

COPY src src
RUN ./mvnw -B -DskipTests package \
    && cp target/football-booking-api-*.jar /workspace/app.jar

FROM eclipse-temurin:21-jre-alpine AS runtime
RUN apk add --no-cache curl \
    && addgroup -S football \
    && adduser -S -G football -h /app football \
    && mkdir -p /app/storage \
    && chown football:football /app/storage

WORKDIR /app
COPY --from=build --chown=football:football /workspace/app.jar /app/app.jar

USER football
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
