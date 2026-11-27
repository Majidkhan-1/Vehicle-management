FROM node:24-alpine AS frontend
WORKDIR /app/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk-jammy AS build
WORKDIR /app
COPY hello.java VehicleServer.java ./
RUN javac --add-modules jdk.httpserver -d out hello.java VehicleServer.java

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
COPY --from=build /app/out ./out
COPY --from=frontend /app/frontend/dist ./frontend/dist
ENV PORT=8080
EXPOSE 8080
CMD ["java", "--add-modules", "jdk.httpserver", "-cp", "out", "hello"]
