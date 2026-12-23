# Build with the backend directory as the Docker context.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY common-contracts/pom.xml common-contracts/pom.xml
COPY event-catalog-service/pom.xml event-catalog-service/pom.xml
COPY seat-inventory-service/pom.xml seat-inventory-service/pom.xml
COPY booking-service/pom.xml booking-service/pom.xml
COPY ticket-audit-service/pom.xml ticket-audit-service/pom.xml
COPY user-auth-service/pom.xml user-auth-service/pom.xml
COPY common-contracts/src/ common-contracts/src/
COPY user-auth-service/src/ user-auth-service/src/
RUN mvn -B -pl user-auth-service -am -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S aasana && adduser -S -G aasana aasana
WORKDIR /app
COPY --from=build --chown=aasana:aasana /build/user-auth-service/target/user-auth-service-*.jar app.jar
USER aasana
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
