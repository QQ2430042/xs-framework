FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/xs-app-config-*-boot.jar app.jar
EXPOSE 18085
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
