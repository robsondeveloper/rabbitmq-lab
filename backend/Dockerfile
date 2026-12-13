# syntax=docker/dockerfile:1
# ---------------------------------------------------------------------------
# Etapa 1: build com Maven + JDK 25
# ---------------------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /build

# Baixa as dependencias primeiro (camada reaproveitada enquanto o pom.xml nao mudar)
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline

COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests

# ---------------------------------------------------------------------------
# Etapa 2: runtime apenas com JRE 25 (imagem menor, sem Maven nem codigo-fonte)
# ---------------------------------------------------------------------------
FROM eclipse-temurin:25-jre

ENV LANGUAGE='pt_BR:pt' \
    TZ=America/Cuiaba \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.util.logging.manager=org.jboss.logmanager.LogManager"

WORKDIR /app

# Layout "fast-jar" do Quarkus: dependencias e codigo em camadas separadas
COPY --from=build --chown=1001:0 /build/target/quarkus-app/lib/ ./lib/
COPY --from=build --chown=1001:0 /build/target/quarkus-app/*.jar ./
COPY --from=build --chown=1001:0 /build/target/quarkus-app/app/ ./app/
COPY --from=build --chown=1001:0 /build/target/quarkus-app/quarkus/ ./quarkus/

# Nunca rodar como root
USER 1001
EXPOSE 28880

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/quarkus-run.jar"]
