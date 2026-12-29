# syntax=docker/dockerfile:1
# Build from the repository root:
#   docker build -f auth-service/Dockerfile .
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
# settings.gradle.kts includes every module, so all of them must exist.
COPY common common
COPY gateway gateway
COPY auth-service auth-service
RUN ./gradlew --no-daemon :auth-service:bootJar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 1001 app
USER app
WORKDIR /app
COPY --from=build /workspace/auth-service/build/libs/app.jar app.jar
EXPOSE 8088
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
