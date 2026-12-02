FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/xs-app-audit-*-boot.jar app.jar
EXPOSE 18084
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
