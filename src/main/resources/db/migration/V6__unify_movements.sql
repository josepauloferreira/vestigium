CREATE EXTENSION IF NOT EXISTS unaccent;

-- One ledger for every stock movement type. Each line stores the signed effect on the item's
-- balance, so a balance is SUM(delta). Existing receipts and initial stock are carried over.

CREATE TABLE movements (
    id UUID PRIMARY KEY,
    type TEXT NOT NULL CHECK (type IN
        ('INITIAL_STOCK', 'ENTRY', 'EXIT', 'RETURN', 'ADJUSTMENT', 'REVERSAL')),
    occurred_at TIMESTAMP(6) WITH TIME ZONE NOT NULL CHECK (isfinite(occurred_at)),
    recorded_at TIMESTAMP(6) WITH TIME ZONE NOT NULL CHECK (isfinite(recorded_at)),
    foreman_id UUID REFERENCES foremen(id),
    adjustment_reason TEXT CHECK (adjustment_reason IN
        ('PHYSICAL_COUNT', 'DAMAGE_OR_LOSS', 'UNRECORDED_EXIT', 'UNRECORDED_ENTRY', 'OTHER')),
    note TEXT CHECK (char_length(note) <= 500),
    reverses_id UUID UNIQUE REFERENCES movements(id),
    CHECK ((type IN ('EXIT', 'RETURN')) = (foreman_id IS NOT NULL)),
    CHECK ((type = 'ADJUSTMENT') = (adjustment_reason IS NOT NULL)),
    CHECK ((type = 'REVERSAL') = (reverses_id IS NOT NULL))
);

CREATE TABLE movement_lines (
    movement_id UUID NOT NULL REFERENCES movements(id),
    line_number INTEGER NOT NULL CHECK (line_number >= 0),
    item_id UUID NOT NULL REFERENCES items(id),
    delta NUMERIC(15, 3) NOT NULL,
    unit_price NUMERIC(15, 4) CHECK (unit_price >= 0),
    PRIMARY KEY (movement_id, line_number),
    UNIQUE (movement_id, item_id)
);

CREATE INDEX movement_lines_item_id_idx ON movement_lines (item_id);
CREATE INDEX movements_occurred_at_idx ON movements (occurred_at);

-- Refuse to round: fail loudly if old data does not fit the new precision.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM stock_entry_lines
               WHERE quantity <> round(quantity, 3) OR quantity >= 1000000000000)
       OR EXISTS (SELECT 1 FROM initial_stock
               WHERE quantity <> round(quantity, 3) OR quantity >= 1000000000000) THEN
        RAISE EXCEPTION 'Existing quantities exceed 3 decimals or the supported magnitude';
    END IF;
END $$;

INSERT INTO movements (id, type, occurred_at, recorded_at)
SELECT id, 'ENTRY', occurred_at, occurred_at FROM stock_entries;

INSERT INTO movement_lines (movement_id, line_number, item_id, delta)
SELECT entry_id, line_number, item_id, quantity FROM stock_entry_lines;

CREATE TEMPORARY TABLE initial_stock_ids ON COMMIT DROP AS
SELECT gen_random_uuid() AS movement_id, item_id, quantity, occurred_at FROM initial_stock;

INSERT INTO movements (id, type, occurred_at, recorded_at)
SELECT movement_id, 'INITIAL_STOCK', occurred_at, occurred_at FROM initial_stock_ids;

INSERT INTO movement_lines (movement_id, line_number, item_id, delta)
SELECT movement_id, 0, item_id, quantity FROM initial_stock_ids;

DROP TABLE stock_entry_lines;
DROP TABLE stock_entries;
DROP TABLE initial_stock;

-- Item names become unique, ignoring case and surrounding spaces. Earlier duplicates get a suffix.
UPDATE items SET name = btrim(name);
UPDATE items i SET name = i.name || ' (' || d.n || ')'
FROM (SELECT id, row_number() OVER (PARTITION BY lower(name) ORDER BY id) AS n FROM items) d
WHERE i.id = d.id AND d.n > 1;
CREATE UNIQUE INDEX items_name_unique_idx ON items (lower(name));
ALTER TABLE items ADD CHECK (char_length(name) BETWEEN 1 AND 200);

UPDATE foremen SET name = btrim(name);
ALTER TABLE foremen ADD CHECK (char_length(name) BETWEEN 1 AND 200);
