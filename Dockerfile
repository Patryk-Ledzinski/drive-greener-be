FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /workspace

COPY gradlew build.gradle settings.gradle ./
COPY gradle/wrapper/ gradle/wrapper/
COPY src/main/ src/main/

RUN sed -i 's/\r$//' gradlew \
    && chmod +x gradlew \
    && ./gradlew --no-daemon bootJar \
    && cp build/libs/*.jar /application.jar

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app

COPY --from=build /application.jar /app/application.jar
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx224m -XX:+UseSerialGC -XX:ActiveProcessorCount=2"
EXPOSE 8080
USER 10001:10001

ENTRYPOINT ["java", "-jar", "/app/application.jar"]
