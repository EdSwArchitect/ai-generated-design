# Multi-stage: build context must be repo root (skaffold uses context: .)
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY goober-service/pom.xml goober-service/
COPY json-ingestor/pom.xml json-ingestor/
RUN mvn -pl json-ingestor dependency:go-offline -B
COPY json-ingestor/src json-ingestor/src
RUN mvn -pl json-ingestor package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/json-ingestor/target/json-ingestor-*.jar app.jar
COPY --from=build /build/json-ingestor/target/lib lib/
EXPOSE 9091
ENTRYPOINT ["java", "-jar", "app.jar"]
