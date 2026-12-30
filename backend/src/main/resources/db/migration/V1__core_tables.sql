-- Money is whole cents. Times are UTC.

CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email         TEXT NOT NULL,
    display_name  TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    role          TEXT NOT NULL,
    CONSTRAINT users_email_key UNIQUE (email),
    CONSTRAINT users_role_known CHECK (role IN ('USER', 'DEMO'))
);

CREATE TABLE auctions (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    seller_id           BIGINT NOT NULL REFERENCES users (id),
    title               TEXT NOT NULL,
    image_key           TEXT NOT NULL,
    start_price_cents   BIGINT NOT NULL,
    min_increment_cents BIGINT NOT NULL,
    current_price_cents BIGINT NOT NULL,          -- equals the start price until the first bid
    current_bidder_id   BIGINT REFERENCES users (id),
    status              TEXT NOT NULL,
    starts_at           TIMESTAMPTZ NOT NULL,
    ends_at             TIMESTAMPTZ NOT NULL,
    version             BIGINT NOT NULL DEFAULT 0, -- the optimistic lock
    CONSTRAINT auctions_start_price_positive CHECK (start_price_cents > 0),
    CONSTRAINT auctions_increment_positive CHECK (min_increment_cents > 0),
    CONSTRAINT auctions_price_never_below_start CHECK (current_price_cents >= start_price_cents),
    CONSTRAINT auctions_status_known CHECK (status IN ('SCHEDULED', 'OPEN', 'CLOSED')),
    CONSTRAINT auctions_ends_after_start CHECK (ends_at > starts_at)
);

-- The closing job looks for open auctions whose end time has passed.
CREATE INDEX auctions_status_ends_at_idx ON auctions (status, ends_at);

-- Accepted bids only.
CREATE TABLE bids (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    auction_id    BIGINT NOT NULL REFERENCES auctions (id),
    bidder_id     BIGINT NOT NULL REFERENCES users (id),
    amount_cents  BIGINT NOT NULL,
    client_bid_id UUID NOT NULL,
    placed_at     TIMESTAMPTZ NOT NULL,
    CONSTRAINT bids_amount_positive CHECK (amount_cents > 0),
    -- A double click must not become two bids.
    CONSTRAINT bids_bidder_client_bid_id_key UNIQUE (bidder_id, client_bid_id)
);

-- Bid history, newest first.
CREATE INDEX bids_auction_id_id_idx ON bids (auction_id, id DESC);
