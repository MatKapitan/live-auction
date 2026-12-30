# Build the jar with the JDK. Nothing from this stage ends up on the server.
# The result is the same for every processor, so this stage always runs on the processor of the builder.
FROM --platform=$BUILDPLATFORM eclipse-temurin:25-jdk-noble AS build
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY src/ src/
# The tests have already run in the pipeline.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp package -DskipTests \
 && mv target/*.jar app.jar \
 && java -Djarmode=tools -jar app.jar extract --layers --destination layers

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
# One layer for each part, the most stable first. After a normal change, the server downloads only the
# last one, which is under 100 kilobytes instead of 60 megabytes.
COPY --from=build /src/layers/dependencies/ ./
COPY --from=build /src/layers/spring-boot-loader/ ./
COPY --from=build /src/layers/snapshot-dependencies/ ./
COPY --from=build /src/layers/application/ ./

# Not root: if somebody breaks into the app, they cannot change the container.
RUN adduser -S -D -H app
USER app
EXPOSE 8080
# Java sees the memory limit of the container. Half of it is for our objects (the heap), the rest is for
# classes, threads and buffers. If the memory is really full, stop, and let Docker start a fresh copy.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
