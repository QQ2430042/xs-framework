FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/xs-app-auth-*-boot.jar app.jar
EXPOSE 18083
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
