# ---- Stage 1: Build ----
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src

RUN apk add --no-cache maven && \
    mvn clean package -DskipTests -q

# ---- Stage 2: Run ----
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# ✅ THIS LINE GOES HERE (INSIDE FILE, NOT TERMINAL)
RUN mkdir -p /app/keystore /app/qr-codes

# Create user
RUN addgroup -S dpp && adduser -S dpp -G dpp

# Copy JAR
COPY --from=build /app/target/digital-product-passport-1.0.0.jar app.jar

# Give permission
RUN chown -R dpp:dpp /app

# Switch user
USER dpp

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]