# Build stage: compile the Spring Boot app with the Maven wrapper (tests run in CI/locally, not here)
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests

# Run stage: small Java 21 runtime, as a non-root user
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home app
COPY --from=build /app/target/*.jar app.jar
USER app
# Render sets PORT; application.yml reads it (server.port=${PORT:8000}).
# Tuned for a 512 MB instance: serial GC, capped heap and metaspace, small thread stacks.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=60 -XX:MaxMetaspaceSize=160m -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8000
CMD ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
