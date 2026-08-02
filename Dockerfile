# Build stage
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build

COPY src ./src
RUN mkdir -p out && find src -name "*.java" | xargs javac -d out

# Production runtime stage
FROM eclipse-temurin:21-jre-alpine AS runner
WORKDIR /app

COPY --from=builder /build/out ./out
COPY radish.conf ./radish.conf

EXPOSE 6379 6380 6378

ENTRYPOINT ["java", "-cp", "/app/out", "com.radish.Main", "/app/radish.conf"]
