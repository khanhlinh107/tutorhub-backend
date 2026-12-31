# syntax=docker/dockerfile:1
# The website and the API in one image, so a deployment has one address and needs no CORS.
# How to run it: docs/deploy.md

FROM node:24-alpine AS web
# The commit of tutorhub-frontend that belongs to this version of the API
ARG FRONTEND_REF=fc71983a2cd736a99218d5a27ae7c6589a685b8a
WORKDIR /web
ADD https://github.com/khanhlinh107/tutorhub-frontend.git#${FRONTEND_REF} .
RUN npm ci && npm run build

FROM maven:3.9-eclipse-temurin-25 AS api
WORKDIR /api
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests
RUN java -Djarmode=tools -jar target/*.jar extract --destination /app --application-filename tutorhub.jar

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=api /app .
COPY --from=web /web/dist web
# For a small server: less memory, and starting takes about a fifth of the CPU time together with the cache below.
# The heap starts at 25 %, because Java exits when the cache does not fit into the 8 MB it would choose for 512 MB.
ENV JAVA_TOOL_OPTIONS="-XX:InitialRAMPercentage=25 -XX:MaxRAMPercentage=50 -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
# Starts once with the in-memory database and stores the loaded classes, then checks that a 512 MB server can load them
RUN java -XX:AOTCacheOutput=tutorhub.aot -Dspring.context.exit=onRefresh -jar tutorhub.jar \
    && java -XX:MaxRAM=512m -XX:AOTCache=tutorhub.aot -cp tutorhub.jar -version
ENV SPRING_PROFILES_ACTIVE=prod APP_WEB_DIR=/app/web
# Uploaded files; mount a volume here to keep them, or set APP_FILES_STORE=database
RUN useradd --system tutorhub && install -d -o tutorhub data/files
USER tutorhub
EXPOSE 8080
CMD ["java", "-XX:AOTCache=tutorhub.aot", "-jar", "tutorhub.jar"]
