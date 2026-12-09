# 1. Start from an image that already has Java 17 (runtime only) on a small Linux
FROM eclipse-temurin:17-jre
# 2. All following commands run inside /app in the container
WORKDIR /app
# 3. Copy the fat JAR from your Mac into the image, renamed to app.jar
COPY warehouse-service/target/warehouse-service-*.jar app.jar
# 4. Document that the app listens on 8083 (documentation only)
EXPOSE 8083
# 5. The command that runs when a container starts
ENTRYPOINT ["java", "-jar", "app.jar"]