# ── Stage 1: build ────────────────────────────────────────────────────────────
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn dependency:go-offline -q

COPY src ./src
RUN mvn package -DskipTests -q

# ── Stage 2: runtime ──────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

COPY --from=build /app/target/*.jar app.jar

RUN mkdir -p /app/uploads && chown -R appuser:appgroup /app
USER appuser

# DB connection — provided at runtime by docker-compose or CI/CD
ARG DB_Host
ARG DB_Port=5432
ARG DB_Name
ARG DB_Username
ARG DB_Password
ARG API_PORT=8080

ENV SPRING_DATASOURCE_URL=jdbc:postgresql://${DB_Host}:${DB_Port}/${DB_Name}
ENV DB_USERNAME=${DB_Username}
ENV DB_PASSWORD=${DB_Password}
ENV SERVER_PORT=${API_PORT}

VOLUME ["/app/uploads"]

EXPOSE 80/tcp

ENTRYPOINT ["java", "-jar", "app.jar"]
