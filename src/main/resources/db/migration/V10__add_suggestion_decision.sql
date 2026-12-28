-- Step 10.2: what an admin decided about a suggested fix. Empty until somebody has decided.
ALTER TABLE ticket_suggestions
    ADD COLUMN decision   text,
    ADD COLUMN decided_by bigint REFERENCES users (id),
    ADD COLUMN decided_at timestamptz,
    -- A decision without a person or a time is refused.
    ADD CONSTRAINT decision_is_complete CHECK (num_nulls(decision, decided_by, decided_at) IN (0, 3));
