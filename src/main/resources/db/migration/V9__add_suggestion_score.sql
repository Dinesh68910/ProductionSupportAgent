-- Step 10.1: how similar the old ticket is, so that an admin can judge the suggested fix.
-- Empty for suggestions that were saved before this step.
ALTER TABLE ticket_suggestions
    ADD COLUMN score double precision;
