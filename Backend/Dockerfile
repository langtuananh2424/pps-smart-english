FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

# glibc (không dùng alpine/musl): cwebp đi kèm Scrimage là binary glibc để đổi ảnh sang WebP (#65). wget cho healthcheck của compose.
FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends wget && rm -rf /var/lib/apt/lists/* \
    && useradd --system --no-create-home app
COPY --from=build /app/target/*.jar app.jar
USER app
EXPOSE 8080
# Hết heap thì ghi dump rồi thoát để Docker khởi động lại, thay vì sống dở. Dump nằm trong container, mất khi deploy bản mới.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-XX:+HeapDumpOnOutOfMemoryError", "-XX:HeapDumpPath=/tmp", "-XX:+ExitOnOutOfMemoryError", "-jar", "app.jar"]
