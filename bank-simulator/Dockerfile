FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B package -DskipTests && java -Djarmode=tools -jar target/*.jar extract --layers --destination layers

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN adduser -S app && mkdir /data && chown app /data
USER app
COPY --from=build /src/layers/dependencies/ ./
COPY --from=build /src/layers/spring-boot-loader/ ./
COPY --from=build /src/layers/snapshot-dependencies/ ./
COPY --from=build /src/layers/application/ ./
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "bank-simulator.jar"]
