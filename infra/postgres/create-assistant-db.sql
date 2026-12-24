-- Creates the assistant database in the shared PostgreSQL server. Safe to run again.
-- Reads the password from the ASSISTANT_DB_PASSWORD environment variable.
\set ON_ERROR_STOP on
\getenv password ASSISTANT_DB_PASSWORD

SELECT 'CREATE ROLE assistant LOGIN'
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'assistant') \gexec
ALTER ROLE assistant PASSWORD :'password';

SELECT 'CREATE DATABASE assistant OWNER assistant'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'assistant') \gexec

-- Each service can only reach its own data.
REVOKE CONNECT ON DATABASE triage FROM PUBLIC;
REVOKE CONNECT ON DATABASE assistant FROM PUBLIC;

\connect assistant
CREATE EXTENSION IF NOT EXISTS vector;
