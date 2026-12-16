# ---------- Build ----------
FROM maven:3.9.6-eclipse-temurin-17 AS build
WORKDIR /app
# Cacheia dependências (só rebaixa se o pom.xml mudar)
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q clean package -DskipTests

# ---------- Runtime ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S app && adduser -S app -G app
COPY --from=build /app/target/*.jar app.jar
USER app

# Limites de memória pensados para planos grátis (512 MB)
ENV JAVA_OPTS="-Xmx320m -Xss512k -XX:+UseSerialGC -XX:MaxMetaspaceSize=128m"
ENV PORT=8080
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
  CMD wget -qO- http://localhost:${PORT}/api/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
