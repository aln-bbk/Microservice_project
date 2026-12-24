FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
COPY src/ src/
RUN ./mvnw -B clean package -DskipTests
RUN mkdir -p /app/unpacked && cd /app/unpacked && jar -xf /app/target/payment-service-0.0.1-SNAPSHOT.jar

FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache curl \
    && addgroup -S appgroup \
    && adduser -S appuser -G appgroup
WORKDIR /app
COPY --from=build --chown=appuser:appgroup /app/unpacked/BOOT-INF/lib /app/lib
COPY --from=build --chown=appuser:appgroup /app/unpacked/META-INF /app/META-INF
COPY --from=build --chown=appuser:appgroup /app/unpacked/BOOT-INF/classes /app/classes
EXPOSE 8083
USER appuser
ENTRYPOINT ["java", "-cp", "/app/classes:/app/lib/*", "org.course_project.paymentservice.PaymentServiceApplication"]

