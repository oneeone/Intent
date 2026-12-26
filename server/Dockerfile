FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY src ./src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/target/intent-server-0.1.0-SNAPSHOT.jar /app/intent-server.jar
EXPOSE 8080
USER 10001
# 生产默认启用 prod profile：JWT_SECRET 必须在容器启动时注入，
# 否则应用 fail closed（不会回退到开发密钥或演示账号）。
ENV SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["java", "-jar", "/app/intent-server.jar"]
