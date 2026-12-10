-- Items get an optional category (EPI, BOTA, OLEO...) for filtering and reports,
-- and METRE joins the physical units (wire rope is counted in metres).
ALTER TABLE items ADD COLUMN category TEXT CHECK (char_length(category) BETWEEN 1 AND 100);

ALTER TABLE items DROP CONSTRAINT items_unit_check;
ALTER TABLE items ADD CONSTRAINT items_unit_check
    CHECK (unit IN ('PAIR', 'UNIT', 'LITRE', 'ROLL', 'KG', 'METRE'));
