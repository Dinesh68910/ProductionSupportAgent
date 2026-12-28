-- Step 8.3: the meaning of each solved ticket as a list of numbers, to find similar tickets.
CREATE TABLE ticket_embeddings (
    -- PRIMARY KEY: at most one embedding per ticket. CASCADE: it is deleted together with its ticket.
    ticket_id bigint PRIMARY KEY REFERENCES tickets (id) ON DELETE CASCADE,
    -- The model that made the numbers. Numbers of different models cannot be compared.
    model     text   NOT NULL,
    -- real[] = a list of numbers; 768 of them with nomic-embed-text.
    embedding real[] NOT NULL
);
