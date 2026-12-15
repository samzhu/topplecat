CREATE SCHEMA reporting;
CREATE TABLE reporting.profile_snapshot(id bigint PRIMARY KEY, payload jsonb NOT NULL);
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;
