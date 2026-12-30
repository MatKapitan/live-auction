# Live auction

An auction site where many people bid on the same item at once, and exactly one of them wins.

**Works today:** create auctions, bid as a demo user, see every bid live, and see who wins. The deployment to AWS is written and rehearsed, but the site is not public yet.

**Planned:** two copies of the app connected by RabbitMQ, then a Redis cache with measurements before and after.

## How it works

Everything runs on one server. Only Caddy can be reached from outside.

```mermaid
flowchart LR
    browsers["Browsers<br/>React app"]

    subgraph server ["One server, Docker Compose"]
        caddy["Caddy<br/>HTTPS, React files"]
        subgraph app ["Spring Boot app"]
            security["Security<br/>login, CSRF check,<br/>rate limits"]
            bidding["Bidding<br/>rules, one short<br/>transaction per bid"]
            jobs["Jobs, every second<br/>open and close auctions"]
            live["Live events<br/>sent after the commit"]
        end
        db[("PostgreSQL<br/>auctions, bids,<br/>users, sessions")]
    end

    browsers -->|"HTTP"| caddy
    caddy --> security --> bidding --> db
    jobs --> db
    bidding -.-> live
    jobs -.-> live
    live -.-> caddy
    caddy -.->|"WebSocket"| browsers
```

Solid lines are requests: load, log in, bid. Dotted lines are events: a new bid, an auction that has closed.

### One bid, step by step

Ana and Ben look at the same auction. Ana bids.

```mermaid
sequenceDiagram
    autonumber
    participant B as Ben's browser
    participant A as Ana's browser
    participant S as Spring Boot app
    participant D as PostgreSQL

    Note over B,S: Opening the auction, the same for Ben
    A->>S: Listen to this auction (WebSocket)
    S-->>A: Confirmed: from now on, no event is missed
    A->>S: Load price and bid history (HTTP)
    S-->>A: €100, version 7

    Note over B,D: Ana bids €105
    A->>S: POST bid (HTTP)
    Note over S: Check login, CSRF token<br/>and rate limit
    S->>D: Read the auction
    D-->>S: €100, version 7
    Note over S: Check the bidding rules

    alt The bid breaks a rule
        S-->>A: 409 with the reason and the next valid bid
    else Somebody else was faster
        S->>D: Save, but only if the version is still 7
        D-->>S: No, it is already 8
        Note over S: Start again with the new price,<br/>up to 8 times
    else The bid is accepted
        S->>D: Save, but only if the version is still 7
        D-->>S: Committed, now version 8
        S-->>B: New bid: €105, version 8 (WebSocket)
        S-->>A: New bid: €105, version 8 (WebSocket)
        S-->>A: 201, your bid was accepted
    end

    Note over B,D: The time is over
    S->>D: A job closes the auction
    S-->>B: Closed, Ana won (WebSocket)
    S-->>A: Closed, Ana won (WebSocket)
```

## How it decides who wins

Every auction row has a version number. A bid is saved only if the version is still the one it read, so two bids can never win on the same price. A bid that loses this race is checked again against the new price, up to 8 times.

[`BidRaceIT`](backend/src/test/java/com/liveauction/bidding/internal/BidRaceIT.java) proves it: 200 people bid on one auction at the same moment, 100 times in a row, against a real PostgreSQL. [`BidAgainstClosingIT`](backend/src/test/java/com/liveauction/BidAgainstClosingIT.java) does the same for bids that arrive while the auction closes.

## How every browser stays up to date

After the commit, the server sends each bid over a WebSocket to everybody who watches the auction. Between two browsers on one computer this takes about 50 ms. Every event carries the version of the auction, so late, repeated and lost events do no harm: [`room.ts`](frontend/src/live/room.ts) ignores old prices, and the page loads the auction again when a version is missing.

Browsers can only listen. Bids go over HTTP, where the login is checked. If a browser loses its connection, it reconnects alone and loads what it missed. Until then the bid button is off, so nobody bids on an old price.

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

The numbers so far: 25 unit tests, 384 integration tests against a real PostgreSQL, and 133 frontend tests.

## Where to look

| Folder | What is in it |
|---|---|
| [`backend/.../auction`](backend/src/main/java/com/liveauction/auction) | The bidding rules, opening and closing auctions |
| [`backend/.../bidding`](backend/src/main/java/com/liveauction/bidding) | Placing a bid: one transaction, with retries |
| [`backend/.../live`](backend/src/main/java/com/liveauction/live) | WebSocket, live events |
| [`backend/.../user`](backend/src/main/java/com/liveauction/user) | Login and demo users |
| [`frontend/src`](frontend/src) | The React app. [`live/`](frontend/src/live) keeps the auction room up to date |
| [`deploy`](deploy) | AWS template, server scripts, LocalStack rehearsal |

## Run it like on the server

[`deploy/server/compose.prod.yaml`](deploy/server/compose.prod.yaml) starts the finished images: Caddy with HTTPS, the app and PostgreSQL. Only Caddy can be reached from outside. The app limits how often one visitor can bid, log in or start auctions, and always keeps four auctions open.

The whole deployment can be rehearsed on your own computer with LocalStack: [how it works](deploy/README.md).

## Built with

Java 25, Spring Boot 4.2, Spring Security, WebSocket (STOMP), PostgreSQL 18, Flyway, Testcontainers. React 19, TypeScript, TanStack Query, Tailwind CSS, Vite, Vitest. Docker, Caddy, GitHub Actions, AWS CloudFormation, LocalStack.
