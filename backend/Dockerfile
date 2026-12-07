# syntax=docker/dockerfile:1

# --- Estágio 1: build com Maven + JDK 21 ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Cache de dependências: copia só o pom primeiro
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Copia o código e empacota (pulando testes — o CI já os roda antes do deploy)
COPY src ./src
RUN mvn -B -q clean package -DskipTests

# --- Estágio 2: runtime enxuto com JRE 21 ---
FROM eclipse-temurin:21-jre-jammy AS runtime
WORKDIR /app

# curl para o HEALTHCHECK + usuário não-root
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/* \
 && groupadd --system spring && useradd --system --gid spring spring
USER spring:spring

COPY --from=build /app/target/*.jar app.jar

ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
EXPOSE 8080

# Healthcheck usa o endpoint do Actuator
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD ["sh", "-c", "curl -fsS http://localhost:8080/actuator/health || exit 1"]

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
