-- The operator sets a minimum per item; at or below it the item shows up as "para repor".
ALTER TABLE items ADD COLUMN minimum_stock NUMERIC(15, 3) CHECK (minimum_stock >= 0);

-- Audit trail of catalog changes: items are edited in place (unlike movements), so every
-- change keeps who made it, when, and the value before and after.
CREATE TABLE item_changes (
    id BIGSERIAL PRIMARY KEY,
    item_id UUID NOT NULL REFERENCES items(id),
    field TEXT NOT NULL CHECK (field IN ('MINIMUM_STOCK')),
    old_value TEXT,
    new_value TEXT,
    changed_at TIMESTAMP(6) WITH TIME ZONE NOT NULL CHECK (isfinite(changed_at)),
    changed_by TEXT NOT NULL CHECK (char_length(changed_by) BETWEEN 1 AND 100)
);

CREATE INDEX item_changes_item_id_idx ON item_changes (item_id, changed_at);
