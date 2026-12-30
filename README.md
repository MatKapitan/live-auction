# Live auction

An auction site where many people bid on the same item at once, and exactly one of them wins.

**Status:** in progress. The backend works: demo login, creating auctions, bidding, and closing on time. The screens come next.

## How it decides who wins

Every auction row has a version number. A bid is saved only if the version is still the one it read, so two bids can never win on the same price. A bid that loses this race is checked again against the new price, up to 8 times.

[`BidRaceIT`](backend/src/test/java/com/liveauction/bidding/internal/BidRaceIT.java) proves it: 200 people bid on one auction at the same moment, 100 times in a row, against a real PostgreSQL. [`BidAgainstClosingIT`](backend/src/test/java/com/liveauction/BidAgainstClosingIT.java) does the same for bids that arrive while the auction closes.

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

Java 25, Spring Boot 4.2, Spring Security, PostgreSQL 18, Flyway, Testcontainers, GitHub Actions.
