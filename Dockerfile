# syntax=docker/dockerfile:1.7

# --- build stage: compile and produce a fat jar -----------------------------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src

# Bring in the wrapper + build scripts first so dependency resolution can be
# cached independently of source changes.
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties /src/
COPY gradle /src/gradle
RUN chmod +x /src/gradlew

# Warm the Gradle cache.
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon --quiet help

# Copy sources and build the fat jar.
COPY src /src/src
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon buildFatJar \
 && cp build/libs/*-all.jar /tmp/app.jar

# --- runtime stage ----------------------------------------------------------
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /tmp/app.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
