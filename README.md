# Live auction

An auction site where many people bid on the same item at once, and exactly one of them wins.

**Status:** in progress. The backend starts, connects to PostgreSQL and creates its tables. Bidding comes next.

## Start it

You need [Docker](https://www.docker.com/products/docker-desktop/) (running) and JDK 25 or newer.

```bash
cd backend
./mvnw spring-boot:run
```

This also starts PostgreSQL. On Windows, use `mvnw.cmd` in the Command Prompt or `.\mvnw.cmd` in PowerShell.

The app is ready when http://localhost:8080/actuator/health answers `"status":"UP"`.

## Test it

```bash
cd backend
./mvnw test      # unit tests, no Docker needed
./mvnw verify    # everything, including tests against a real PostgreSQL
```

Classes named `*Test` are unit tests. Classes named `*IT` are integration tests and start their own database, so your local data is never touched.

## Built with

Java 25, Spring Boot 4.2, PostgreSQL 18, Flyway, Testcontainers, GitHub Actions.
