-- Idempotent schema updates for production databases running Hibernate ddl-auto=validate
ALTER TABLE IF EXISTS sections
    ADD COLUMN IF NOT EXISTS coordinator_faculty_id BIGINT;

ALTER TABLE IF EXISTS class_sessions
    ADD COLUMN IF NOT EXISTS session_type VARCHAR(30) DEFAULT 'TIMETABLE';
