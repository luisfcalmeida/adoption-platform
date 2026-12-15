# The React app: dependencies first (cached while package-lock.json doesn't change), then the build.
FROM node:24-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
# Packaged into the jar's static/ (build.gradle, processResources), served from the API's origin.
COPY --from=frontend /app/frontend/dist ./frontend/dist
RUN chmod +x gradlew
RUN ./gradlew bootJar --no-daemon

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/build/libs/adoption-platform-0.0.1-SNAPSHOT.jar app.jar
ENTRYPOINT ["java", "-Xmx300m", "-jar", "app.jar"]