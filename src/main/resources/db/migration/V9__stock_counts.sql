-- Rotating physical counts. Each count keeps what the system expected and what was found on the
-- shelf for every counted item, including the ones that matched, so "when was this item last
-- counted, and did it match?" has an answer. Differences become one ADJUSTMENT (PHYSICAL_COUNT).
CREATE TABLE stock_counts (
    id UUID PRIMARY KEY,
    counted_at TIMESTAMP(6) WITH TIME ZONE NOT NULL CHECK (isfinite(counted_at)),
    counted_by TEXT NOT NULL CHECK (char_length(counted_by) BETWEEN 1 AND 100),
    note TEXT CHECK (char_length(note) <= 500),
    adjustment_id UUID UNIQUE REFERENCES movements(id)
);

CREATE TABLE stock_count_lines (
    count_id UUID NOT NULL REFERENCES stock_counts(id),
    item_id UUID NOT NULL REFERENCES items(id),
    expected NUMERIC(15, 3) NOT NULL,
    counted NUMERIC(15, 3) NOT NULL CHECK (counted >= 0),
    PRIMARY KEY (count_id, item_id)
);

CREATE INDEX stock_count_lines_item_id_idx ON stock_count_lines (item_id);
CREATE INDEX stock_counts_counted_at_idx ON stock_counts (counted_at);
