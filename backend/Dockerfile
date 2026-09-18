FROM maven:3.9.11-eclipse-temurin-21 AS build

ARG MODULE
WORKDIR /workspace

COPY pom.xml ./
COPY smart-mall-app/pom.xml smart-mall-app/pom.xml
COPY mall-ops-mcp/pom.xml mall-ops-mcp/pom.xml
RUN mvn -B -ntp -pl "${MODULE}" -am dependency:go-offline

COPY smart-mall-app/src smart-mall-app/src
COPY mall-ops-mcp/src mall-ops-mcp/src
RUN mvn -B -ntp -pl "${MODULE}" -am package -DskipTests

FROM eclipse-temurin:21-jre

ARG MODULE
WORKDIR /app
COPY --from=build "/workspace/${MODULE}/target/${MODULE}-1.0.0.jar" application.jar

EXPOSE 8080 8081
ENTRYPOINT ["java", "-jar", "/app/application.jar"]
