# Live auction

An auction site where many people bid on the same item at once, and exactly one of them wins.

**Status:** in progress. You can create auctions, bid as a demo user, and see every bid live. It is ready for a public server. Next: two copies of the app with RabbitMQ.

## How it decides who wins

Every auction row has a version number. A bid is saved only if the version is still the one it read, so two bids can never win on the same price. A bid that loses this race is checked again against the new price, up to 8 times.

[`BidRaceIT`](backend/src/test/java/com/liveauction/bidding/internal/BidRaceIT.java) proves it: 200 people bid on one auction at the same moment, 100 times in a row, against a real PostgreSQL. [`BidAgainstClosingIT`](backend/src/test/java/com/liveauction/BidAgainstClosingIT.java) does the same for bids that arrive while the auction closes.

## How every browser stays up to date

After the commit, the server sends each bid over a WebSocket to everybody who watches the auction. Between two browsers on one computer this takes about 50 ms. Every event carries the version of the auction, so late, repeated and lost events do no harm: [`room.ts`](frontend/src/live/room.ts) ignores old prices, and the page loads the auction again when a version is missing.

Browsers can only listen. Bids go over HTTP, where the login is checked.

## Start it

You need [Docker](https://www.docker.com/products/docker-desktop/) (running), JDK 25 or newer, and [Node.js](https://nodejs.org/) 24 or newer.

Start the backend. This also starts PostgreSQL. On Windows, use `mvnw.cmd` in the Command Prompt or `.\mvnw.cmd` in PowerShell.

```bash
cd backend
./mvnw spring-boot:run
```

Start the frontend in a second terminal:

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173 and click **Enter as demo bidder**. To bid against yourself, open a second browser or a private window.

## Test it

```bash
cd backend
./mvnw test      # unit tests, no Docker needed
./mvnw verify    # everything, including tests against a real PostgreSQL
```

```bash
cd frontend
npm test -- --run
```

In the backend, classes named `*Test` are unit tests. Classes named `*IT` are integration tests and start their own database, so your local data is never touched.

## Run it like on the server

[`deploy/server/compose.prod.yaml`](deploy/server/compose.prod.yaml) starts the finished images: Caddy with HTTPS, the app and PostgreSQL. Only Caddy can be reached from outside. The app limits how often one visitor can bid, log in or start auctions, and always keeps four auctions open.

The whole deployment can be rehearsed on your own computer with LocalStack: [how it works](deploy/README.md).

## Built with

Java 25, Spring Boot 4.2, Spring Security, WebSocket (STOMP), PostgreSQL 18, Flyway, Testcontainers. React 19, TypeScript, TanStack Query, Tailwind CSS, Vite, Vitest. Docker, Caddy, GitHub Actions, AWS CloudFormation, LocalStack.
