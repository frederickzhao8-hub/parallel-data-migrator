FROM maven:3.9.8-eclipse-temurin-17 AS build

WORKDIR /workspace

COPY pom.xml .
RUN mvn --batch-mode -q -DskipTests dependency:go-offline

COPY src src
RUN mvn --batch-mode -q -DskipTests clean package

FROM eclipse-temurin:17-jre

WORKDIR /app
COPY --from=build /workspace/target/parallel-data-migrator-*.jar /app/parallel-data-migrator.jar

ENTRYPOINT ["java", "-jar", "/app/parallel-data-migrator.jar"]
CMD ["--help"]
