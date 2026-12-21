-- H2 has no full-text search equivalent to PostgreSQL's tsvector, so the default profile
-- falls back to LIKE matching (see PortableLikeSearch). This index only helps title sorts.
CREATE INDEX ix_local_record_title ON local_record (title);
