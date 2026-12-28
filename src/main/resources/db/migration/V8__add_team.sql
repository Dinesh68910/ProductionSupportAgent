-- Step 9.3: the team that works on a ticket when the AI has no fix to suggest.
ALTER TABLE ticket_suggestions
    ADD COLUMN team text;

-- These rows have no fix and no team. Without them, the app handles their tickets again and adds the team.
DELETE FROM ticket_suggestions WHERE state IN ('NO_MATCH', 'FAILED');
