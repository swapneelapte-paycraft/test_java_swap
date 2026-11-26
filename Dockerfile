FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml ./
COPY .mvn ./.mvn
COPY mvnw ./
RUN chmod +x mvnw && ./mvnw -B dependency:go-offline
COPY src ./src
RUN ./mvnw -B -DskipTests package

FROM eclipse-temurin:17-jre AS runtime
WORKDIR /app
RUN useradd --create-home --shell /bin/bash appuser
COPY --from=build --chown=appuser:appuser /app/target/*.jar app.jar
USER appuser

EXPOSE 9081
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
