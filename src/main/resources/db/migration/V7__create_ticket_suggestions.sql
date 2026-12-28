-- Step 9.1: the fix that the AI suggests for a ticket, taken from an old solved ticket.
-- A ticket without a row here still waits for its suggestion.
CREATE TABLE ticket_suggestions (
    -- PRIMARY KEY: at most one suggestion per ticket. CASCADE: it is deleted together with its ticket.
    ticket_id     bigint      PRIMARY KEY REFERENCES tickets (id) ON DELETE CASCADE,
    state         text        NOT NULL,
    -- How often the AI was asked without success.
    failures      integer     NOT NULL,
    -- Only while waiting after a failure: do not try again before this time.
    next_try_at   timestamptz,
    -- The answer of the model. source_ticket is what it wrote, such as TKT-924; nobody has checked it yet.
    source_ticket text,
    fix           text
);
