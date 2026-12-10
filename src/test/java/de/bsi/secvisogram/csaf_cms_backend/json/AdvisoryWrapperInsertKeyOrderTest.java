package de.bsi.secvisogram.csaf_cms_backend.json;

import static de.bsi.secvisogram.csaf_cms_backend.fixture.CsafDocumentJsonCreator.csafToRequest;
import static de.bsi.secvisogram.csaf_cms_backend.json.VersioningType.Semantic;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.ThrowingConsumer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;

/**
 * When the backend inserts a value into a node of the CSAF document, the keys of that node are in alphabetical order
 * right after the insertion, whatever order the client sent them in. Nodes the backend does not insert into keep the
 * order of the client. Arrays keep their order; a new element is appended.
 *
 * <p>The tests call the insert operations of the {@link AdvisoryWrapper} and check the node at once.</p>
 */
public class AdvisoryWrapperInsertKeyOrderTest {

    private static final String DATE = "2024-01-02T00:00:00Z";

    /** Tracking as sent by a client: the keys are not in alphabetical order. */
    private static final String UNSORTED_TRACKING = """
            "tracking": {"version": "0.0.1", "status": "draft",
              "revision_history": [{"summary": "first", "number": "0.0.1", "date": "2024-01-01T00:00:00Z"}]}""";

    private static AdvisoryWrapper advisoryWithDocument(String documentJson) throws IOException, CsafException {
        String advisoryJson = """
                {"owner": "John", "type": "Advisory", "workflowState": "Draft",
                 "csaf": {"vulnerabilities": [{"title": "v", "cve": "CVE-2024-0001"}],
                          "document": %s}}""".formatted(documentJson);
        return AdvisoryWrapper.createFromStream(new ByteArrayInputStream(advisoryJson.getBytes(StandardCharsets.UTF_8)));
    }

    private static AdvisoryWrapper advisoryWithTracking(String trackingEntry) throws IOException, CsafException {
        return advisoryWithDocument("{\"title\": \"t\", \"category\": \"c\", " + trackingEntry + "}");
    }

    private static List<String> keys(JsonNode node) {
        return node.properties().stream().map(Map.Entry::getKey).toList();
    }

    private static List<String> sorted(List<String> keys) {
        return keys.stream().sorted().toList();
    }

    private static void assertSorted(String node, JsonNode value) {
        assertEquals(sorted(keys(value)), keys(value), "keys of " + node + " are sorted: " + keys(value));
    }

    // -------------------------------------------------------------------------
    // document/tracking
    // -------------------------------------------------------------------------

    private static Stream<Arguments> insertsIntoTracking() {
        return Stream.of(
                Arguments.of("id", (ThrowingConsumer<AdvisoryWrapper>) a -> a.setDocumentTrackingId("EX-1")),
                Arguments.of("current_release_date",
                        (ThrowingConsumer<AdvisoryWrapper>) a -> a.setDocumentTrackingCurrentReleaseDate(DATE)),
                Arguments.of("initial_release_date",
                        (ThrowingConsumer<AdvisoryWrapper>) a -> a.setDocumentTrackingInitialReleaseDate(DATE)),
                Arguments.of("generator",
                        (ThrowingConsumer<AdvisoryWrapper>) a -> a.setDocumentTrackingGeneratorEngineName("Engine")),
                Arguments.of("generator",
                        (ThrowingConsumer<AdvisoryWrapper>) a -> a.setDocumentTrackingGeneratorEngineVersion("1")),
                Arguments.of("id",
                        (ThrowingConsumer<AdvisoryWrapper>) a -> a.setTemporaryTrackingId("example", "5", 1L)),
                Arguments.of("id",
                        (ThrowingConsumer<AdvisoryWrapper>) a -> a.setFinalTrackingId("example", "5", 1L))
        );
    }

    @ParameterizedTest(name = "insert {0} into tracking")
    @MethodSource("insertsIntoTracking")
    public void insertIntoTrackingSortsTracking(String insertedKey, ThrowingConsumer<AdvisoryWrapper> insert)
            throws Throwable {
        AdvisoryWrapper advisory = advisoryWithTracking(UNSORTED_TRACKING);
        assertEquals(List.of("version", "status", "revision_history"), keys(advisory.at("/csaf/document/tracking")),
                "the client sent tracking unsorted");

        insert.accept(advisory);

        JsonNode tracking = advisory.at("/csaf/document/tracking");
        assertTrue(tracking.has(insertedKey), insertedKey + " is inserted");
        assertSorted("document/tracking", tracking);
        assertEquals("0.0.1", tracking.get("version").asString(), "values stay");
        assertEquals("draft", tracking.get("status").asString(), "values stay");
    }

    @ParameterizedTest(name = "insert {0} into tracking leaves the nodes around it")
    @MethodSource("insertsIntoTracking")
    public void insertIntoTrackingKeepsOrderOfOtherNodes(String insertedKey, ThrowingConsumer<AdvisoryWrapper> insert)
            throws Throwable {
        AdvisoryWrapper advisory = advisoryWithTracking(UNSORTED_TRACKING);

        insert.accept(advisory);

        JsonNode csaf = advisory.getCsaf();
        assertEquals(List.of("vulnerabilities", "document"), keys(csaf));
        assertEquals(List.of("title", "category", "tracking"), keys(csaf.get("document")));
        assertEquals(List.of("title", "cve"), keys(csaf.at("/vulnerabilities/0")));
    }

    @Test
    public void insertOfEngineNameSortsGeneratorEngine() throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithTracking(
                "\"tracking\": {\"generator\": {\"engine\": {\"version\": \"1\"}}}");

        advisory.setDocumentTrackingGeneratorEngineName("Engine");

        assertEquals(List.of("name", "version"), keys(advisory.at("/csaf/document/tracking/generator/engine")));
    }

    @Test
    public void insertOfEngineSortsGenerator() throws IOException, CsafException {
        // "zeta" is only here so that appending "engine" would not be in order
        AdvisoryWrapper advisory = advisoryWithTracking("\"tracking\": {\"generator\": {\"zeta\": \"1\"}}");

        advisory.setDocumentTrackingGeneratorEngineName("Engine");

        assertEquals(List.of("engine", "zeta"), keys(advisory.at("/csaf/document/tracking/generator")));
        assertEquals(List.of("name"), keys(advisory.at("/csaf/document/tracking/generator/engine")));
    }

    @Test
    public void insertOfGeneratorSortsTrackingAndEngine() throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithTracking(UNSORTED_TRACKING);

        advisory.setDocumentTrackingGeneratorEngineVersion("1");
        advisory.setDocumentTrackingGeneratorEngineName("Engine");

        assertEquals(List.of("generator", "revision_history", "status", "version"),
                keys(advisory.at("/csaf/document/tracking")));
        assertEquals(List.of("name", "version"), keys(advisory.at("/csaf/document/tracking/generator/engine")));
    }

    // -------------------------------------------------------------------------
    // document/tracking/revision_history
    // -------------------------------------------------------------------------

    @Test
    public void addRevisionHistoryElementSortsKeysOfNewElementAndAppendsIt() throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithTracking(UNSORTED_TRACKING);

        advisory.addRevisionHistoryElement("second", "legacy-1", DATE);

        JsonNode history = advisory.at("/csaf/document/tracking/revision_history");
        assertEquals(2, history.size());
        assertEquals("first", history.at("/0/summary").asString(), "array order stays, the new element is last");
        assertEquals("second", history.at("/1/summary").asString());
        assertEquals(List.of("date", "legacy_version", "number", "summary"), keys(history.get(1)));
        assertEquals(List.of("summary", "number", "date"), keys(history.get(0)),
                "an element the backend does not insert into keeps the order of the client");
    }

    @Test
    public void addRevisionHistoryElementSortsTrackingWhenItCreatesTheHistory() throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithTracking("\"tracking\": {\"version\": \"0.0.1\", \"status\": \"draft\"}");

        advisory.addRevisionHistoryElement("first", null, DATE);

        assertEquals(List.of("revision_history", "status", "version"), keys(advisory.at("/csaf/document/tracking")));
        assertEquals(List.of("date", "number", "summary"),
                keys(advisory.at("/csaf/document/tracking/revision_history/0")));
    }

    @Test
    public void editLastRevisionHistoryElementSortsElementWhenItInsertsLegacyVersion()
            throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithTracking(UNSORTED_TRACKING);

        advisory.editLastRevisionHistoryElement("changed", "legacy-1", DATE);

        assertEquals(List.of("date", "legacy_version", "number", "summary"),
                keys(advisory.at("/csaf/document/tracking/revision_history/0")));
        assertEquals("changed", advisory.at("/csaf/document/tracking/revision_history/0/summary").asString());
    }

    @Test
    public void setLastRevisionHistoryElementNumberSortsElementWhenItInsertsNumber() throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithTracking("""
                "tracking": {"version": "0.0.1", "revision_history": [{"summary": "first", "date": "2024-01-01T00:00:00Z"}]}""");

        advisory.setLastRevisionHistoryElementNumberAndDate("0.0.2", DATE);

        assertEquals(List.of("date", "number", "summary"),
                keys(advisory.at("/csaf/document/tracking/revision_history/0")));
    }

    // -------------------------------------------------------------------------
    // document: tracking is inserted into it
    // -------------------------------------------------------------------------

    @Test
    public void insertOfTrackingSortsDocument() throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithDocument("{\"title\": \"t\", \"lang\": \"en\", \"category\": \"c\"}");

        advisory.setDocumentTrackingVersion("0.0.1");

        assertEquals(List.of("category", "lang", "title", "tracking"), keys(advisory.at("/csaf/document")));
        assertEquals(List.of("vulnerabilities", "document"), keys(advisory.getCsaf()), "csaf: nothing inserted");
    }

    @Test
    public void newAdvisoryFromClientCsafHasDocumentSortedAfterTrackingIsInserted() throws IOException, CsafException {
        AdvisoryWrapper advisory = AdvisoryWrapper.createNewFromCsaf(csafToRequest(
                "{\"document\": {\"title\": \"t\", \"lang\": \"en\", \"category\": \"c\"}}"), "Mustermann",
                Semantic.name());

        assertEquals(List.of("category", "lang", "title", "tracking"), keys(advisory.at("/csaf/document")));
        assertEquals(List.of("status", "version"), keys(advisory.at("/csaf/document/tracking")));
    }

    // -------------------------------------------------------------------------
    // document/references
    // -------------------------------------------------------------------------

    @Test
    public void insertOfReferencesSortsDocumentAndNewEntries() throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithDocument(
                "{\"title\": \"t\", \"lang\": \"en\", \"category\": \"c\", " + UNSORTED_TRACKING + "}");
        advisory.setDocumentTrackingId("example-2024-00001");

        advisory.generateOrUpdateSelfReference("https://example.com", true);

        assertEquals(List.of("category", "lang", "references", "title", "tracking"), keys(advisory.at("/csaf/document")));
        JsonNode references = advisory.at("/csaf/document/references");
        assertEquals(2, references.size());
        references.forEach(entry -> assertEquals(List.of("category", "summary", "url"), keys(entry)));
    }

    @Test
    public void insertOfReferenceEntriesKeepsExistingEntriesAndAppends() throws IOException, CsafException {
        AdvisoryWrapper advisory = advisoryWithDocument("""
                {"title": "t", "category": "c", %s,
                 "references": [{"url": "https://other.example", "summary": "other", "category": "external"}]}"""
                .formatted(UNSORTED_TRACKING));
        advisory.setDocumentTrackingId("example-2024-00001");

        advisory.generateOrUpdateSelfReference("https://example.com", true);

        JsonNode references = advisory.at("/csaf/document/references");
        assertEquals(3, references.size());
        assertEquals("other", references.at("/0/summary").asString(), "array order stays, new entries are last");
        assertEquals(List.of("url", "summary", "category"), keys(references.get(0)),
                "an entry the backend does not insert into keeps the order of the client");
        assertEquals(List.of("category", "summary", "url"), keys(references.get(1)));
        assertEquals(List.of("category", "summary", "url"), keys(references.get(2)));
        assertEquals(List.of("title", "category", "tracking", "references"), keys(advisory.at("/csaf/document")),
                "nothing is inserted into document, it keeps the order of the client");
    }
}
