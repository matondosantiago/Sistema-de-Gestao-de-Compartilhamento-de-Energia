# Uma única receita para os três serviços Java (--build-arg MODULE=...)
FROM maven:3.9-eclipse-temurin-25 AS build
ARG MODULE
WORKDIR /src
COPY pom.xml .
COPY common common
COPY coordinator coordinator
COPY central central
COPY consumer-node consumer-node
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -q -pl ${MODULE} -am package

FROM eclipse-temurin:25-jre
ARG MODULE
COPY --from=build /src/${MODULE}/target/app.jar /app.jar
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app.jar"]
