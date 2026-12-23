-- V2__product_tree_search.sql
-- Columns for searching CSAF documents by properties of product_tree (see documents/product_tree_search_spec.md).
--
-- Like the columns of V1 they are generated from csaf_jsonb, so every write keeps them consistent, and each has a GIN
-- index for the Equal filter (array @> value). The product_tree is optional and its branches are recursive, so the
-- paths use the jsonpath accessor ** (any depth). A product (full_product_name) is in branches[].product,
-- full_product_names[] or product_paths[].full_product_name (CSAF 2.0: relationships[].full_product_name); every path
-- reads CSAF 2.0 and 2.1.

-- The distinct JSON strings the path matches, as an array; other JSON types are skipped. For ** paths: use lax paths
-- (a strict path raises an error, and so rejects the write, if a key is absent, e.g. in a document without
-- product_tree), and lax returns a value once per way to reach it, hence DISTINCT.
CREATE FUNCTION csaf_strings_distinct(j jsonb, path jsonpath) RETURNS text[]
    LANGUAGE sql
    IMMUTABLE
AS
$$
SELECT ARRAY(SELECT DISTINCT v #>> '{}' FROM jsonb_path_query(j, path) v WHERE jsonb_typeof(v) = 'string');
$$;

-- The same for the union of two paths, e.g. a field that is called differently in CSAF 2.0 and 2.1
CREATE FUNCTION csaf_strings_distinct(j jsonb, path jsonpath, path2 jsonpath) RETURNS text[]
    LANGUAGE sql
    IMMUTABLE
AS
$$
SELECT ARRAY(SELECT DISTINCT v #>> '{}'
             FROM (SELECT jsonb_path_query(j, path) UNION ALL SELECT jsonb_path_query(j, path2)) AS m(v)
             WHERE jsonb_typeof(v) = 'string');
$$;

ALTER TABLE advisories
    -- the products
    ADD COLUMN product_ids TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb, 'lax $.product_tree.**.product_id')) STORED,
    -- the names of products, not of branches
    ADD COLUMN product_names TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb, 'lax $.product_tree.** ? (exists(@.product_id)).name')) STORED,
    -- product_identification_helper
    ADD COLUMN product_cpes TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.product_identification_helper.cpe')) STORED,
    -- purls[] in CSAF 2.1, purl in CSAF 2.0
    ADD COLUMN product_purls TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.product_identification_helper.purls[*]',
            'lax $.product_tree.**.product_identification_helper.purl')) STORED,
    ADD COLUMN product_serial_numbers TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.product_identification_helper.serial_numbers[*]')) STORED,
    ADD COLUMN product_model_numbers TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.product_identification_helper.model_numbers[*]')) STORED,
    ADD COLUMN product_skus TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.product_identification_helper.skus[*]')) STORED,
    ADD COLUMN product_sbom_urls TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.product_identification_helper.sbom_urls[*]')) STORED,
    -- the file name and the hash value are separate columns: a filter on both can match two different hashes
    ADD COLUMN product_hash_filenames TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.product_identification_helper.hashes[*].filename')) STORED,
    ADD COLUMN product_hash_values TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.product_identification_helper.hashes[*].file_hashes[*].value')) STORED,
    ADD COLUMN product_group_ids TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb, 'lax $.product_tree.product_groups[*].group_id')) STORED,
    -- the names of all branches at any depth, whatever their category
    ADD COLUMN branch_names TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb, 'lax $.product_tree.**.branches[*].name')) STORED,
    -- the names of the branches of one category, at any depth
    ADD COLUMN branch_vendors TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.branches[*] ? (@.category == "vendor").name')) STORED,
    ADD COLUMN branch_product_names TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.branches[*] ? (@.category == "product_name").name')) STORED,
    ADD COLUMN branch_product_versions TEXT[] NOT NULL GENERATED ALWAYS AS
        (csaf_strings_distinct(csaf_jsonb,
            'lax $.product_tree.**.branches[*] ? (@.category == "product_version").name')) STORED;

CREATE INDEX advisories_product_ids_idx ON advisories USING gin (product_ids);
CREATE INDEX advisories_product_names_idx ON advisories USING gin (product_names);
CREATE INDEX advisories_product_cpes_idx ON advisories USING gin (product_cpes);
CREATE INDEX advisories_product_purls_idx ON advisories USING gin (product_purls);
CREATE INDEX advisories_product_serial_numbers_idx ON advisories USING gin (product_serial_numbers);
CREATE INDEX advisories_product_model_numbers_idx ON advisories USING gin (product_model_numbers);
CREATE INDEX advisories_product_skus_idx ON advisories USING gin (product_skus);
CREATE INDEX advisories_product_sbom_urls_idx ON advisories USING gin (product_sbom_urls);
CREATE INDEX advisories_product_hash_filenames_idx ON advisories USING gin (product_hash_filenames);
CREATE INDEX advisories_product_hash_values_idx ON advisories USING gin (product_hash_values);
CREATE INDEX advisories_product_group_ids_idx ON advisories USING gin (product_group_ids);
CREATE INDEX advisories_branch_names_idx ON advisories USING gin (branch_names);
CREATE INDEX advisories_branch_vendors_idx ON advisories USING gin (branch_vendors);
CREATE INDEX advisories_branch_product_names_idx ON advisories USING gin (branch_product_names);
CREATE INDEX advisories_branch_product_versions_idx ON advisories USING gin (branch_product_versions);
