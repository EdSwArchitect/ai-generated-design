# Multi-stage: build context must be repo root (skaffold uses context: .)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY goober-service/pom.xml goober-service/
COPY json-ingestor/pom.xml json-ingestor/
RUN mvn -pl goober-service dependency:go-offline -B
COPY goober-service/src goober-service/src
RUN mvn -pl goober-service package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/goober-service/target/goober-service-*.jar app.jar
COPY --from=build /build/goober-service/target/lib lib/
EXPOSE 8080 9090
ENTRYPOINT ["java", "-jar", "app.jar"]
