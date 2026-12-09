FROM gradle:8.14-jdk21 AS builder
WORKDIR /app

COPY build.gradle settings.gradle ./
COPY src ./src

RUN gradle shadowJar --no-daemon

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN mkdir -p /app/config /app/logs /app/out/cards

COPY --from=builder /app/build/libs/mealcard-generator.jar app.jar

COPY src/main/resources/app.properties /app/config/app.properties

EXPOSE 90

ENTRYPOINT ["java", \
            "-Dfile.encoding=UTF-8", \
            "-Dapp.config=/app/config/app.properties", \
            "-jar", "app.jar"]