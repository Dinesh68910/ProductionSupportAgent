-- Step 1.1: creates the login and database used by the application.
-- Run once as the PostgreSQL administrator (postgres). Safe to run again.

-- Stop at the first error instead of continuing half-finished.
\set ON_ERROR_STOP on

-- 1. Create the application's own login, without administrator rights.
--    PostgreSQL has no CREATE ROLE IF NOT EXISTS, so the SELECT builds the
--    command only when the role is missing, and \gexec runs what it built.
SELECT 'CREATE ROLE support_agent LOGIN'
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'support_agent')
\gexec

-- 2. Ask for the password twice, hidden. It is never written in this file.
\echo Choose a password for the support_agent login:
\password support_agent

-- 3. Create the database, owned by that login.
SELECT 'CREATE DATABASE support_agent OWNER support_agent'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'support_agent')
\gexec

\echo Done: database and login support_agent are ready.
