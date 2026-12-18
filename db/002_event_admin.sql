ALTER TABLE app_users ADD COLUMN is_admin boolean NOT NULL DEFAULT false;
CREATE INDEX events_by_start ON events (starts_at, id);
