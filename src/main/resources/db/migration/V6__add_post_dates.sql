-- A post without published_at is a draft: only an admin can see it.
ALTER TABLE posts
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN published_at TIMESTAMPTZ;

-- Everything written before this migration is already public. Its real date was
-- never recorded, so it gets the time of the migration.
UPDATE posts
SET published_at = updated_at;
