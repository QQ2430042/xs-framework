FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/xs-app-console-*-boot.jar app.jar
EXPOSE 18088
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
