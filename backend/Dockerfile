FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw

COPY src/ src/
RUN ./mvnw -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app

RUN apk add --no-cache tesseract-ocr tesseract-ocr-data-eng tesseract-ocr-data-hin \
    && wget -q 'https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/87416418657359cb625c412a48b6e1d6d41c29bd/mar.traineddata' -O /usr/share/tessdata/mar.traineddata \
    && echo '0ba3f2d116972e72fe9e176bc84c38e81dfb6670f4ed1f7f6c8e16a27da7cb61  /usr/share/tessdata/mar.traineddata' | sha256sum -c - \
    && addgroup -S truthlens && adduser -S truthlens -G truthlens
COPY --from=builder /app/target/*.jar app.jar
RUN chown truthlens:truthlens app.jar

USER truthlens
EXPOSE 8080

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]

