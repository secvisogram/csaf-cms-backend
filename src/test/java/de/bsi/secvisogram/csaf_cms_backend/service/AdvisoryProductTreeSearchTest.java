package de.bsi.secvisogram.csaf_cms_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsi.secvisogram.csaf_cms_backend.PostgreSQLExtension;
import de.bsi.secvisogram.csaf_cms_backend.config.CsafRoles;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafExceptionKey;
import de.bsi.secvisogram.csaf_cms_backend.model.filter.Expression;
import de.bsi.secvisogram.csaf_cms_backend.model.filter.OperatorExpression;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryInformationResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryPageResponse;
import java.sql.Array;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * Search of the paged advisory list by properties of the product_tree: the generated columns of the V2 migration and
 * their selectors. See documents/product_tree_search_spec.md.
 */
@SpringBootTest(properties = {
        "csaf.workflow.allowOwnDocumentsApproved=true",
})
@ExtendWith(PostgreSQLExtension.class)
@DirtiesContext
@SpringJUnitConfig
public class AdvisoryProductTreeSearchTest {

    /**
     * CSAF 2.1: products at three branch levels (vendor, product_name, product_version), in full_product_names and
     * in product_paths; every product_identification_helper field; a product group.
     */
    private static final String CSAF_21 = """
            {"document": {"category": "csaf_base", "csaf_version": "2.1", "title": "V21",
               "tracking": {"id": "ID-21", "version": "1.0.0"}},
             "product_tree": {
               "branches": [{"category": "vendor", "name": "ACME", "branches": [
                 {"category": "product_name", "name": "Widget", "branches": [
                   {"category": "product_version", "name": "1.0", "product": {
                      "name": "ACME Widget 1.0", "product_id": "CSAFPID-1",
                      "product_identification_helper": {
                        "cpe": "cpe:2.3:a:acme:widget:1.0:*:*:*:*:*:*:*",
                        "purls": ["pkg:generic/acme/widget@1.0", "pkg:generic/acme/widget@1.0?arch=x64"],
                        "serial_numbers": ["SN-12345", "SN-999"],
                        "model_numbers": ["MODEL-A"],
                        "skus": ["SKU-1"],
                        "sbom_urls": ["https://example.com/sbom/widget-1.0.json"],
                        "hashes": [
                          {"filename": "widget.exe", "file_hashes": [
                            {"algorithm": "sha256", "value": "aaa111"}, {"algorithm": "sha512", "value": "bbb222"}]},
                          {"filename": "widget.dll", "file_hashes": [{"algorithm": "sha256", "value": "ccc333"}]}],
                        "x_generic_uris": [{"namespace": "urn:x", "uri": "urn:x:not-searched"}]}}},
                   {"category": "product_version", "name": "2.0", "product": {
                      "name": "ACME Widget 2.0", "product_id": "CSAFPID-2"}}]}]}],
               "full_product_names": [{"name": "Standalone", "product_id": "CSAFPID-9",
                  "product_identification_helper": {"skus": ["SKU-1", "SKU-2"]}}],
               "product_groups": [{"group_id": "CSAFGID-1", "product_ids": ["CSAFPID-1", "CSAFPID-9"]}],
               "product_paths": [{"beginning_product_reference": "CSAFPID-1",
                  "subpaths": [{"category": "installed_on", "next_product_reference": "CSAFPID-9"}],
                  "full_product_name": {"name": "Widget on Standalone", "product_id": "CSAFPID-10"}}]}}""";

    /** CSAF 2.0: a vendor branch with a product at the first level, purl (not purls), relationships. */
    private static final String CSAF_20 = """
            {"document": {"category": "csaf_base", "csaf_version": "2.0", "title": "V20",
               "tracking": {"id": "ID-20", "version": "1.0.0"}},
             "product_tree": {
               "branches": [{"category": "vendor", "name": "OldCo", "product": {
                  "name": "Legacy", "product_id": "L1",
                  "product_identification_helper": {"purl": "pkg:generic/oldco/legacy@1"}}}],
               "relationships": [{"category": "installed_on", "product_reference": "L1",
                  "relates_to_product_reference": "L1",
                  "full_product_name": {"name": "Legacy on Legacy", "product_id": "L2"}}]}}""";

    /** A document without product_tree: the write must not fail. */
    private static final String NO_PRODUCT_TREE = """
            {"document": {"category": "csaf_base", "title": "NoTree", "tracking": {"id": "ID-NO", "version": "1.0.0"}}}""";

    /** product_tree without branches. */
    private static final String ONLY_FULL_PRODUCT_NAMES = """
            {"document": {"category": "csaf_base", "title": "NoBranches",
               "tracking": {"id": "ID-NB", "version": "1.0.0"}},
             "product_tree": {"full_product_names": [{"name": "Lonely", "product_id": "CSAFPID-LONELY"}]}}""";

    /** The same values twice, and values that are not strings (not valid CSAF, but must not reject the write). */
    private static final String DUPLICATES_AND_NON_STRINGS = """
            {"document": {"category": "csaf_base", "title": "Odd", "tracking": {"id": "ID-ODD", "version": "1.0.0"}},
             "product_tree": {
               "branches": [{"category": "vendor", "name": "Dup", "branches": [{"category": "vendor", "name": "Dup"}]}],
               "full_product_names": [
                 {"name": "Same", "product_id": "CSAFPID-ODD",
                  "product_identification_helper": {"serial_numbers": ["SN-ODD", "SN-ODD", 42, null, {"a": 1}]}},
                 {"name": "Same", "product_id": "CSAFPID-ODD"}]}}""";

    @Autowired
    private AdvisoryService advisoryService;

    @Autowired
    private JdbcTemplate jdbc;

    private UUID insert(String csaf) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO advisories (id, owner, updated_by, workflow_state, csaf) VALUES (?, ?, ?, ?, ?)",
                id, "author1", "author1", "Draft", csaf);
        return id;
    }

    private void seedAll() {
        insert(CSAF_21);
        insert(CSAF_20);
        insert(NO_PRODUCT_TREE);
        insert(ONLY_FULL_PRODUCT_NAMES);
        insert(DUPLICATES_AND_NON_STRINGS);
    }

    private List<String> titles(Expression filter) throws Exception {
        AdvisoryPageResponse page = advisoryService.getAdvisoryPage(AdvisorySearchUtil.expression2Json(filter),
                0, 50, List.of("title"));
        return page.items().stream().map(AdvisoryInformationResponse::getTitle).toList();
    }

    private List<String> titlesEqual(String value, String selector) throws Exception {
        return titles(OperatorExpression.equal(value, "csaf", "product_tree", selector));
    }

    private List<String> column(UUID id, String column) {
        Array array = jdbc.queryForObject("SELECT " + column + " FROM advisories WHERE id = ?", Array.class, id);
        try {
            return Arrays.stream((Object[]) array.getArray()).map(String::valueOf).sorted().toList();
        } catch (SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void storesTheValuesOfAllProductLocationsAtAnyDepth() {
        UUID id = insert(CSAF_21);
        // branch product, standalone full_product_name and product_paths product
        assertEquals(List.of("CSAFPID-1", "CSAFPID-10", "CSAFPID-2", "CSAFPID-9"), column(id, "product_ids"));
        // names of products only: none of the branch names ACME, Widget, 1.0, 2.0
        assertEquals(List.of("ACME Widget 1.0", "ACME Widget 2.0", "Standalone", "Widget on Standalone"),
                column(id, "product_names"));
        assertEquals(List.of("cpe:2.3:a:acme:widget:1.0:*:*:*:*:*:*:*"), column(id, "product_cpes"));
        assertEquals(List.of("pkg:generic/acme/widget@1.0", "pkg:generic/acme/widget@1.0?arch=x64"),
                column(id, "product_purls"));
        assertEquals(List.of("SN-12345", "SN-999"), column(id, "product_serial_numbers"));
        assertEquals(List.of("MODEL-A"), column(id, "product_model_numbers"));
        assertEquals(List.of("SKU-1", "SKU-2"), column(id, "product_skus"));
        assertEquals(List.of("https://example.com/sbom/widget-1.0.json"), column(id, "product_sbom_urls"));
        assertEquals(List.of("widget.dll", "widget.exe"), column(id, "product_hash_filenames"));
        assertEquals(List.of("aaa111", "bbb222", "ccc333"), column(id, "product_hash_values"));
        assertEquals(List.of("CSAFGID-1"), column(id, "product_group_ids"));
        assertEquals(List.of("1.0", "2.0", "ACME", "Widget"), column(id, "branch_names"));
        assertEquals(List.of("ACME"), column(id, "branch_vendors"));
        assertEquals(List.of("Widget"), column(id, "branch_product_names"));
        assertEquals(List.of("1.0", "2.0"), column(id, "branch_product_versions"));
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void readsCsaf20() {
        UUID id = insert(CSAF_20);
        assertEquals(List.of("L1", "L2"), column(id, "product_ids"));
        assertEquals(List.of("Legacy", "Legacy on Legacy"), column(id, "product_names"));
        assertEquals(List.of("pkg:generic/oldco/legacy@1"), column(id, "product_purls"));
        assertEquals(List.of("OldCo"), column(id, "branch_vendors"));
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void aDocumentWithoutProductTreeGivesEmptyArraysAndIsWritten() {
        UUID id = insert(NO_PRODUCT_TREE);
        for (String column : ALL_COLUMNS.keySet()) {
            assertEquals(List.of(), column(id, column), column);
        }
        UUID noBranches = insert(ONLY_FULL_PRODUCT_NAMES);
        assertEquals(List.of("CSAFPID-LONELY"), column(noBranches, "product_ids"));
        assertEquals(List.of(), column(noBranches, "branch_vendors"));
        assertEquals(List.of(), column(noBranches, "branch_product_versions"));
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void storesEachValueOnceAndIgnoresValuesThatAreNotStrings() {
        UUID id = insert(DUPLICATES_AND_NON_STRINGS);
        assertEquals(List.of("CSAFPID-ODD"), column(id, "product_ids"));
        assertEquals(List.of("Same"), column(id, "product_names"));
        assertEquals(List.of("SN-ODD"), column(id, "product_serial_numbers"));
        assertEquals(List.of("Dup"), column(id, "branch_vendors"));
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void filtersByEveryProductTreeSelector() throws Exception {
        seedAll();
        // a value in a branch three levels deep, and the same value (a product id) in full_product_names
        assertEquals(List.of("V21"), titlesEqual("CSAFPID-1", "product_id"));
        assertEquals(List.of("V21"), titlesEqual("CSAFPID-9", "product_id"));
        assertEquals(List.of("V21"), titlesEqual("CSAFPID-10", "product_id"));
        assertEquals(List.of("V20"), titlesEqual("L2", "product_id"));
        assertEquals(List.of("V21"), titlesEqual("ACME Widget 2.0", "product_name"));
        assertEquals(List.of(), titlesEqual("ACME", "product_name")); // a branch name, not a product name
        assertEquals(List.of("V21"), titlesEqual("cpe:2.3:a:acme:widget:1.0:*:*:*:*:*:*:*", "cpe"));
        assertEquals(List.of("V21"), titlesEqual("pkg:generic/acme/widget@1.0", "purl"));
        assertEquals(List.of("V20"), titlesEqual("pkg:generic/oldco/legacy@1", "purl"));
        assertEquals(List.of("V21"), titlesEqual("SN-12345", "serial_number"));
        assertEquals(List.of("V21"), titlesEqual("MODEL-A", "model_number"));
        assertEquals(List.of("V21"), titlesEqual("SKU-2", "sku"));
        assertEquals(List.of("V21"), titlesEqual("https://example.com/sbom/widget-1.0.json", "sbom_url"));
        assertEquals(List.of("V21"), titlesEqual("widget.dll", "hash_filename"));
        assertEquals(List.of("V21"), titlesEqual("bbb222", "hash_value"));
        assertEquals(List.of("V21"), titlesEqual("CSAFGID-1", "group_id"));
        assertEquals(List.of("V21"), titlesEqual("ACME", "vendor"));
        assertEquals(List.of("V20"), titlesEqual("OldCo", "vendor"));
        assertEquals(List.of("V21"), titlesEqual("ACME", "branch_name"));
        assertEquals(List.of("V21"), titlesEqual("Widget", "branch_name"));
        assertEquals(List.of("V21"), titlesEqual("2.0", "branch_name"));
        assertEquals(List.of("V20"), titlesEqual("OldCo", "branch_name"));
        assertEquals(List.of("V21"), titlesEqual("Widget", "branch_product_name"));
        assertEquals(List.of("V21"), titlesEqual("2.0", "branch_product_version"));
    }

    /** x_generic_uris and the hash algorithm are not stored, so the paged list rejects them. */
    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void rejectsProductTreeFieldsThatAreNotStored() {
        seedAll();
        for (String selector : List.of("x_generic_uri", "hash_algorithm", "branches", "product")) {
            CsafException ex = assertThrows(CsafException.class, () -> titlesEqual("x", selector));
            assertEquals(CsafExceptionKey.InvalidFilterExpression, ex.getExceptionKey());
        }
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void filtersWithContainsIgnoreCaseAndOtherOperators() throws Exception {
        seedAll();
        assertEquals(List.of("V21"),
                titles(OperatorExpression.containsIgnoreCase("widget 2", "csaf", "product_tree", "product_name")));
        assertEquals(List.of("V20", "V21"),
                titles(OperatorExpression.containsIgnoreCase("C", "csaf", "product_tree", "vendor")).stream()
                        .sorted().toList());
        // the selector works without the leading csaf as well
        assertEquals(List.of("V21"), titles(OperatorExpression.equal("SKU-1", "product_tree", "sku")));
        // notEqual: some element differs (like for cves)
        assertTrue(titles(OperatorExpression.notEqual("SKU-1", "csaf", "product_tree", "sku")).contains("V21"));
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void anUpdateReplacesTheValues() throws Exception {
        UUID id = insert(CSAF_21);
        assertEquals(List.of("V21"), titlesEqual("CSAFPID-1", "product_id"));

        jdbc.update("UPDATE advisories SET csaf = ? WHERE id = ?", CSAF_20, id);

        assertEquals(List.of(), titlesEqual("CSAFPID-1", "product_id"));
        assertEquals(List.of(), titlesEqual("ACME", "vendor"));
        assertEquals(List.of("V20"), titlesEqual("L1", "product_id"));
        assertEquals(List.of("L1", "L2"), column(id, "product_ids"));
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void theFilterOnTheDocumentFieldsStillWorks() throws Exception {
        seedAll();
        assertEquals(List.of("V21"), titles(OperatorExpression.equal("ID-21", "csaf", "document", "tracking", "id")));
    }

    /** Column name to the selector that reads it. */
    private static final Map<String, String> ALL_COLUMNS = Map.ofEntries(
            Map.entry("product_ids", "product_id"),
            Map.entry("product_names", "product_name"),
            Map.entry("product_cpes", "cpe"),
            Map.entry("product_purls", "purl"),
            Map.entry("product_serial_numbers", "serial_number"),
            Map.entry("product_model_numbers", "model_number"),
            Map.entry("product_skus", "sku"),
            Map.entry("product_sbom_urls", "sbom_url"),
            Map.entry("product_hash_filenames", "hash_filename"),
            Map.entry("product_hash_values", "hash_value"),
            Map.entry("product_group_ids", "group_id"),
            Map.entry("branch_names", "branch_name"),
            Map.entry("branch_vendors", "vendor"),
            Map.entry("branch_product_names", "branch_product_name"),
            Map.entry("branch_product_versions", "branch_product_version"));

    /**
     * The Equal filter (array @> value) can use a GIN index on every column: with sequential scans switched off the
     * planner must pick an index of the column. (With few rows it would not choose it otherwise.)
     */
    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void everyColumnHasAnIndexThatTheEqualFilterCanUse() {
        seedAll();
        List<String> withoutIndex = new ArrayList<>();
        for (String column : ALL_COLUMNS.keySet()) {
            String plan = jdbc.execute((ConnectionCallback<String>) connection -> {
                try (var statement = connection.createStatement()) {
                    statement.execute("SET enable_seqscan = off");
                    try (var rows = statement.executeQuery("EXPLAIN SELECT id FROM advisories WHERE " + column
                            + " @> ARRAY[CAST('x' AS text)]")) {
                        StringBuilder text = new StringBuilder();
                        while (rows.next()) {
                            text.append(rows.getString(1)).append('\n');
                        }
                        return text.toString();
                    } finally {
                        statement.execute("RESET enable_seqscan");
                    }
                }
            });
            if (!plan.contains("advisories_" + column + "_idx")) {
                withoutIndex.add(column + ": " + plan);
            }
        }
        assertEquals(List.of(), withoutIndex);
    }
}
