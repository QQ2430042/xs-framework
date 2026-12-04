FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/xs-app-customer-*-boot.jar app.jar
EXPOSE 18089
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
