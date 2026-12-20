FROM eclipse-temurin:25-jre
WORKDIR /app
COPY build/libs/surf-link-server.jar /app/server.jar
USER 10001:10001
EXPOSE 25565
ENTRYPOINT ["java", "-jar", "/app/server.jar"]
