FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/xs-app-order-*-boot.jar app.jar
EXPOSE 18087
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
