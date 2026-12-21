-- Full-text search for the local index. Title is weighted above creators and subjects,
-- which are weighted above the abstract.
ALTER TABLE local_record
    ADD COLUMN search_vector tsvector GENERATED ALWAYS AS (
        setweight(to_tsvector('english', coalesce(title, '')), 'A') ||
        setweight(to_tsvector('english', coalesce(creators, '') || ' ' || coalesce(subjects, '')), 'B') ||
        setweight(to_tsvector('english', coalesce(description, '')), 'C')
    ) STORED;

CREATE INDEX ix_local_record_search_vector ON local_record USING GIN (search_vector);
