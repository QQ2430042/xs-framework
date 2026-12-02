FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/xs-app-authz-*-boot.jar app.jar
EXPOSE 18086
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
