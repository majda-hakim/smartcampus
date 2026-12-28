# Stage 1 : Build
FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml .
RUN mvn dependency:go-offline -B

COPY src ./src
RUN mvn clean package -DskipTests

# Stage 2 : Runtime
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app

RUN addgroup -S app && adduser -S -u 10001 -G app app
COPY --from=build --chown=app:app /app/target/tp-devops-1.0.0.jar app.jar

EXPOSE 8080

USER 10001:10001
ENTRYPOINT ["java", "-jar", "app.jar"]