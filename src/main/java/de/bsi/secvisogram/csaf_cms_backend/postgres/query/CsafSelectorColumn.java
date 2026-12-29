package de.bsi.secvisogram.csaf_cms_backend.postgres.query;

import java.util.Map;

/**
 * The column that stores the value of a CSAF selector, so that the paged list (v2) can filter on the column instead of
 * a JSON path on the document.
 *
 * @param column the column name
 * @param kind   how the value of the column is compared
 */
record CsafSelectorColumn(String column, Kind kind) {

    /** How the value of the column is compared. */
    enum Kind { TEXT, TIMESTAMP, TEXT_ARRAY, TIMESTAMP_ARRAY }

    /**
     * CSAF selectors (without the optional leading {@code csaf}) that {@code advisories} also stores in a column, which
     * are generated from the csaf_jsonb column. Only the paged list (v2) filters on them; the list v1
     * filters every CSAF selector by a JSON path on the document.
     * All selectors exist unchanged in CSAF 2.0 and 2.1. The derived CVSS scores and the revision history length are
     * not listed: they are aggregates (a maximum, a count) and do not answer a filter on a CSAF path identically.
     */
    static final Map<String, CsafSelectorColumn> ADVISORIES = Map.ofEntries(
            Map.entry("document.tracking.id", new CsafSelectorColumn("tracking_id", Kind.TEXT)),
            Map.entry("document.title", new CsafSelectorColumn("document_title", Kind.TEXT)),
            Map.entry("document.tracking.version", new CsafSelectorColumn("tracking_version", Kind.TEXT)),
            Map.entry("document.tracking.status", new CsafSelectorColumn("tracking_status", Kind.TEXT)),
            Map.entry("document.category", new CsafSelectorColumn("category", Kind.TEXT)),
            Map.entry("document.csaf_version", new CsafSelectorColumn("csaf_version", Kind.TEXT)),
            Map.entry("document.distribution.tlp.label", new CsafSelectorColumn("tlp", Kind.TEXT)),
            Map.entry("document.publisher.name", new CsafSelectorColumn("publisher_name", Kind.TEXT)),
            Map.entry("document.publisher.category", new CsafSelectorColumn("publisher_category", Kind.TEXT)),
            Map.entry("document.publisher.namespace", new CsafSelectorColumn("publisher_namespace", Kind.TEXT)),
            // the selectors of the revision history have no [] (like vulnerabilities.ids.text): any revision matches
            Map.entry("document.tracking.revision_history.date",
                    new CsafSelectorColumn("revision_dates", Kind.TIMESTAMP_ARRAY)),
            Map.entry("document.tracking.revision_history.number",
                    new CsafSelectorColumn("revision_numbers", Kind.TEXT_ARRAY)),
            Map.entry("document.tracking.revision_history.summary",
                    new CsafSelectorColumn("revision_summaries", Kind.TEXT_ARRAY)),
            Map.entry("document.tracking.current_release_date",
                    new CsafSelectorColumn("current_release_date", Kind.TIMESTAMP)),
            Map.entry("document.tracking.initial_release_date",
                    new CsafSelectorColumn("initial_release_date", Kind.TIMESTAMP)),
            Map.entry("document.tracking.aliases", new CsafSelectorColumn("aliases", Kind.TEXT_ARRAY)),
            Map.entry("vulnerabilities.cve", new CsafSelectorColumn("cves", Kind.TEXT_ARRAY)),
            Map.entry("vulnerabilities.ids.text", new CsafSelectorColumn("vul_ids", Kind.TEXT_ARRAY)),
            // product_tree: flat names, not paths into the tree. The branches are recursive and a product is in
            // branches[].product, full_product_names[] or product_paths[], so the column holds the values of all
            // places at any depth. See documents/product_tree_search_spec.md
            Map.entry("product_tree.product_id", new CsafSelectorColumn("product_ids", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.product_name", new CsafSelectorColumn("product_names", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.cpe", new CsafSelectorColumn("product_cpes", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.purl", new CsafSelectorColumn("product_purls", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.serial_number",
                    new CsafSelectorColumn("product_serial_numbers", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.model_number", new CsafSelectorColumn("product_model_numbers", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.sku", new CsafSelectorColumn("product_skus", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.sbom_url", new CsafSelectorColumn("product_sbom_urls", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.hash_filename",
                    new CsafSelectorColumn("product_hash_filenames", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.hash_value", new CsafSelectorColumn("product_hash_values", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.group_id", new CsafSelectorColumn("product_group_ids", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.branch_name", new CsafSelectorColumn("branch_names", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.vendor", new CsafSelectorColumn("branch_vendors", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.branch_product_name",
                    new CsafSelectorColumn("branch_product_names", Kind.TEXT_ARRAY)),
            Map.entry("product_tree.branch_product_version",
                    new CsafSelectorColumn("branch_product_versions", Kind.TEXT_ARRAY)));
}
