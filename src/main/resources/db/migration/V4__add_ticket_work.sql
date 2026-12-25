-- Step 6.3: who works on a ticket, and how it was solved.
ALTER TABLE tickets
    -- Empty until somebody is assigned. The database refuses a user who does not exist.
    ADD COLUMN assignee_id bigint REFERENCES users (id),
    ADD COLUMN solution    text,
    -- Goes up with every change, so two people cannot overwrite each other's work.
    ADD COLUMN version     bigint NOT NULL DEFAULT 0;
