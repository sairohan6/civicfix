FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
# "sh", because a checkout on Windows does not mark mvnw as executable. The tests are left out: they need Docker.
RUN --mount=type=cache,target=/root/.m2 sh ./mvnw -B -ntp -q package -DskipTests && mv target/civicfix-*.jar app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 1001 civicfix && mkdir /uploads && chown civicfix /uploads
USER civicfix
WORKDIR /app
COPY --from=build /app/app.jar .
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8081
CMD ["java", "-jar", "app.jar"]
