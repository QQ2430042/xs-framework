FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/xs-app-product-*-boot.jar app.jar
EXPOSE 18090
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
