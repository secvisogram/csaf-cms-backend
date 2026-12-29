-- V3__document_search_columns.sql
-- Columns for searching CSAF documents by the publisher category and namespace and by the revision history (date,
-- number, summary), so that the paged list (v2) can filter on them.
--
-- Like the columns of V1 they are generated from csaf_jsonb, so every write keeps them consistent. The revision
-- history is an array, so its columns are arrays too: a document matches if any revision matches. The values of one
-- revision are in three independent columns, so a filter on two of them can match two different revisions.

-- The CSAF date-times the path matches, as an array; other JSON types and values that csaf_timestamp rejects are
-- skipped. IMMUTABLE because csaf_timestamp is.
CREATE FUNCTION csaf_timestamps(j jsonb, path jsonpath) RETURNS timestamptz[]
    LANGUAGE sql
    IMMUTABLE
AS
$$
SELECT ARRAY(SELECT ts
             FROM (SELECT csaf_timestamp(v #>> '{}') AS ts
                   FROM jsonb_path_query(j, path) v
                   WHERE jsonb_typeof(v) = 'string') AS t
             WHERE ts IS NOT NULL);
$$;

ALTER TABLE advisories
    ADD COLUMN publisher_category TEXT GENERATED ALWAYS AS (csaf_jsonb #>> '{document,publisher,category}') STORED,
    ADD COLUMN publisher_namespace TEXT GENERATED ALWAYS AS (csaf_jsonb #>> '{document,publisher,namespace}') STORED,
    ADD COLUMN revision_dates TIMESTAMPTZ[] NOT NULL GENERATED ALWAYS AS
        (csaf_timestamps(csaf_jsonb, 'lax $.document.tracking.revision_history[*].date')) STORED,
    ADD COLUMN revision_numbers TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings(csaf_jsonb, 'lax $.document.tracking.revision_history[*].number')) STORED,
    ADD COLUMN revision_summaries TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings(csaf_jsonb, 'lax $.document.tracking.revision_history[*].summary')) STORED;

-- for the Equal filter (array @> value); the other operators and the free text summary do not use an index
CREATE INDEX advisories_revision_numbers_idx ON advisories USING gin (revision_numbers);
CREATE INDEX advisories_revision_dates_idx ON advisories USING gin (revision_dates);
