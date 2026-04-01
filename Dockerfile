FROM maven:3.9.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml ./
COPY src ./src

RUN mvn clean package -DskipTests

FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /app/target/privacy-chat-app-1.0.0.jar app.jar

ENV SERVER_PORT=10000

EXPOSE 10000

CMD ["java", "-jar", "app.jar"]
