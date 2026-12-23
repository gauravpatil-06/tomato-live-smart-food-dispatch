# Stage 1: Build Spring Boot backend JAR using Maven and Java 21
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /build

# Copy only backend build descriptor and source files
COPY backend/pom.xml ./backend/pom.xml
COPY backend/src ./backend/src

# Build the executable Spring Boot JAR (skip tests during image build)
RUN mvn -B -f backend/pom.xml -DskipTests package

# Stage 2: Minimal Java 21 JRE runtime image
FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

# Create non-root runtime user
RUN groupadd --system spring && useradd --system --gid spring spring

# Copy only the generated executable Spring Boot JAR
COPY --from=build /build/backend/target/tomato-live-1.0.0.jar /app/app.jar
RUN chown spring:spring /app/app.jar

USER spring

ENV SPRING_PROFILES_ACTIVE=prod
ENV PORT=10000

EXPOSE 10000

# Bind to Render's PORT environment variable (fallback to 10000) and run with prod profile
ENTRYPOINT ["sh", "-c", "exec java -Dserver.port=${PORT:-10000} -Dspring.profiles.active=${SPRING_PROFILES_ACTIVE:-prod} -jar /app/app.jar"]
