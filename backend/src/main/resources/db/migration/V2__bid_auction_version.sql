-- The version of the auction after this bid. It gives the bids of one auction a clear order, and
-- lets a repeated request return exactly the first answer.
ALTER TABLE bids ADD COLUMN auction_version BIGINT NOT NULL;
