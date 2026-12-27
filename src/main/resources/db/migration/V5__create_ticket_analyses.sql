-- Step 7.5: what the AI found out about a ticket. A ticket without a row here still waits for the AI.
-- A separate table, so that saving an analysis never disturbs an admin who is editing the ticket.
CREATE TABLE ticket_analyses (
    -- PRIMARY KEY: at most one analysis per ticket.
    ticket_id   bigint      PRIMARY KEY REFERENCES tickets (id),
    state       text        NOT NULL,
    -- How often the model was asked without success.
    failures    integer     NOT NULL,
    -- Only while waiting after a failure: do not try again before this time.
    next_try_at timestamptz,
    -- Only for manual review: why a person must read the email.
    reason      text,
    -- The answer of the model; empty until the analysis is done.
    category    text,
    urgency     text,
    error       text,
    summary     text
);
