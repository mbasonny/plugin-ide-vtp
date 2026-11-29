# syntax=docker/dockerfile:1

# ---- build: compile the processor, then the showcase that uses it ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY vtp-annotations/pom.xml vtp-annotations/
COPY vtp-processor/pom.xml vtp-processor/
COPY vtp-sample/pom.xml vtp-sample/
COPY vtp-showcase/pom.xml vtp-showcase/
RUN mvn -B -q -pl vtp-showcase -am dependency:go-offline -DexcludeReactor=true || true
COPY . .
RUN mvn -B -q -pl vtp-showcase -am package -DskipTests \
 && java -Djarmode=tools -jar vtp-showcase/target/vtp-showcase.jar extract --destination /workspace/app

# ---- runtime: a JDK (not a JRE) because the playground runs javac ----
FROM eclipse-temurin:21-jdk
RUN groupadd --system vtp && useradd --system --gid vtp --home /app vtp
WORKDIR /app
COPY --from=build --chown=vtp:vtp /workspace/app/ /app/
USER vtp
ENV PORT=8109 \
    JAVA_OPTS="-Xmx384m -XX:+UseSerialGC"
EXPOSE 8109
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/vtp-showcase.jar"]
