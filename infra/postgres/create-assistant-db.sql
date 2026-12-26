-- Crea la base de datos del asistente en el servidor PostgreSQL compartido. Se puede repetir sin riesgo.
-- Lee la contraseña de la variable de entorno ASSISTANT_DB_PASSWORD.
\set ON_ERROR_STOP on
\getenv password ASSISTANT_DB_PASSWORD

SELECT 'CREATE ROLE assistant LOGIN'
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'assistant') \gexec
ALTER ROLE assistant PASSWORD :'password';

SELECT 'CREATE DATABASE assistant OWNER assistant'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'assistant') \gexec

-- Cada servicio solo puede acceder a sus propios datos.
REVOKE CONNECT ON DATABASE triage FROM PUBLIC;
REVOKE CONNECT ON DATABASE assistant FROM PUBLIC;

\connect assistant
CREATE EXTENSION IF NOT EXISTS vector;
