package de.bsi.secvisogram.csaf_cms_backend.service;

import static de.bsi.secvisogram.csaf_cms_backend.fixture.CsafDocumentJsonCreator.csafToRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;

import de.bsi.secvisogram.csaf_cms_backend.PostgreSQLExtension;
import de.bsi.secvisogram.csaf_cms_backend.config.CsafRoles;
import de.bsi.secvisogram.csaf_cms_backend.model.WorkflowState;
import de.bsi.secvisogram.csaf_cms_backend.validator.ValidatorServiceClient;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The key order of a saved document survives the round trip request, database, response. The keys are chosen so that
 * neither the alphabetical order nor the order of a jsonb column (by length, then bytewise) equals the saved order.
 * The server saves a node it inserts values into with its keys sorted alphabetically (document/tracking here). So the
 * documents carry an empty tracking: with none, the server would insert it into document and sort that, too.
 */
@SpringBootTest(properties = {
        "csaf.workflow.allowOwnDocumentsApproved=true",
})
@ExtendWith(PostgreSQLExtension.class)
@DirtiesContext
@SpringJUnitConfig
public class AdvisoryCsafKeyOrderTest {

    private static final JsonMapper JSON_MAPPER = new JsonMapper();

    private static final String FIRST = """
            {"vulnerabilities": [{"title": "v", "cve": "CVE-2024-0001"}],
             "document": {"title": "t", "category": "c", "lang": "en", "tracking": {}}}""";
    private static final String SECOND = """
            {"document": {"lang": "de", "category": "c", "title": "t2", "tracking": {}},
             "vulnerabilities": [{"cve": "CVE-2024-0002", "title": "v"}]}""";

    @Autowired
    private AdvisoryService advisoryService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void savedKeyOrderIsStoredAndReturned() throws Exception {
        IdAndRevision created = advisoryService.addAdvisory(csafToRequest(FIRST));

        assertFirstOrder(JSON_MAPPER.readTree(jdbc.queryForObject("SELECT csaf FROM advisories", String.class)));
        assertFirstOrder(advisoryService.getAdvisory(created.getId()).getCsaf());
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void keyOrderOfAnUpdateIsStoredAndReturned() throws Exception {
        IdAndRevision created = advisoryService.addAdvisory(csafToRequest(FIRST));
        advisoryService.updateAdvisory(created.getId(), created.getRevision(), csafToRequest(SECOND));

        assertSecondOrder(JSON_MAPPER.readTree(jdbc.queryForObject("SELECT csaf FROM advisories", String.class)));
        assertSecondOrder(advisoryService.getAdvisory(created.getId()).getCsaf());
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void trackingWrittenByTheServerIsSavedSortedAlphabetically() throws Exception {
        // like a new document from the editor: of tracking only the generator, the server adds the rest
        IdAndRevision created = advisoryService.addAdvisory(csafToRequest("""
                {"document": {"title": "t", "category": "c", "lang": "en",
                  "tracking": {"generator": {"engine": {"version": "1", "name": "Secvisogram"}}}}}"""));
        assertTrackingSorted();

        advisoryService.changeAdvisoryWorkflowState(created.getId(), created.getRevision(),
                WorkflowState.Review, null, null);
        assertTrackingSorted();
        assertEquals(List.of("title", "category", "lang"),
                names(storedCsaf().get("document"), Set.of("title", "category", "lang")),
                "outside tracking the saved order stays");

        JsonNode returned = advisoryService.getAdvisory(created.getId()).getCsaf();
        assertEquals(keys(storedCsaf().at("/document/tracking")), keys(returned.at("/document/tracking")));
    }

    /** The order of the keys of an imported tracking, as the client sent it. The server inserts nothing into it. */
    private static final List<String> CLIENT_TRACKING_ORDER = List.of("version", "status", "initial_release_date",
            "id", "current_release_date", "revision_history");

    @Test
    @WithMockUser(username = "manager", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR,
            CsafRoles.ROLE_PUBLISHER})
    public void importedTrackingKeepsTheOrderOfTheClient() throws Exception {
        try (MockedStatic<ValidatorServiceClient> validatorMock = Mockito.mockStatic(ValidatorServiceClient.class)) {
            validatorMock.when(() -> ValidatorServiceClient.isCsafValid(any(), any())).thenReturn(Boolean.TRUE);

            advisoryService.importAdvisory(JSON_MAPPER.readTree("""
                    {"document": {"title": "t", "category": "c", "lang": "en",
                      "tracking": {"version": "1.0.0", "status": "final",
                        "initial_release_date": "2022-09-08T12:33:45.678Z", "id": "EX-2022-1",
                        "current_release_date": "2022-09-08T12:33:45.678Z",
                        "revision_history": [{"summary": "s", "number": "1.0.0", "date": "2022-09-08T12:33:45.678Z"}]}}}"""));
        }

        JsonNode tracking = storedCsaf().at("/document/tracking");
        assertEquals(CLIENT_TRACKING_ORDER, keys(tracking), "the import inserts nothing into tracking");
        assertEquals(List.of("summary", "number", "date"), keys(tracking.at("/revision_history/0")));
        assertEquals(List.of("title", "category", "lang", "tracking"), keys(storedCsaf().get("document")));
    }

    @Test
    @WithMockUser(username = "author1", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR})
    public void workflowStepThatWritesNothingToTrackingKeepsItsOrder() throws Exception {
        IdAndRevision created = advisoryService.addAdvisory(csafToRequest(FIRST));
        // a document saved before keys were sorted: tracking is not in alphabetical order
        jdbc.update("UPDATE advisories SET csaf = ?", JSON_MAPPER.writeValueAsString(JSON_MAPPER.readTree("""
                {"document": {"title": "t", "category": "c", "lang": "en",
                  "tracking": {"version": "0.0.1", "status": "draft", "id": "EX-TEMP-1",
                    "revision_history": [{"summary": "s", "number": "0.0.1", "date": "2022-09-08T12:33:45.678Z"}]}}}""")));

        advisoryService.changeAdvisoryWorkflowState(created.getId(), created.getRevision(),
                WorkflowState.Review, null, null);

        JsonNode tracking = storedCsaf().at("/document/tracking");
        assertEquals(List.of("version", "status", "id", "revision_history"), keys(tracking),
                "with the default tracking id phase Review inserts nothing into tracking");
        assertEquals(List.of("summary", "number", "date"), keys(tracking.at("/revision_history/0")));
    }

    private JsonNode storedCsaf() {
        return JSON_MAPPER.readTree(jdbc.queryForObject("SELECT csaf FROM advisories", String.class));
    }

    private void assertTrackingSorted() {
        JsonNode tracking = storedCsaf().at("/document/tracking");
        assertEquals(List.of("current_release_date", "generator", "id", "revision_history", "status", "version"),
                keys(tracking));
        assertEquals(List.of("name", "version"), keys(tracking.at("/generator/engine")));
        tracking.get("revision_history").forEach(entry ->
                assertEquals(keys(entry).stream().sorted().toList(), keys(entry)));
    }

    private static List<String> keys(JsonNode node) {
        return node.properties().stream().map(Map.Entry::getKey).toList();
    }

    private static void assertFirstOrder(JsonNode csaf) {
        assertEquals(List.of("vulnerabilities", "document"), names(csaf, Set.of("vulnerabilities", "document")));
        assertEquals(List.of("title", "category", "lang"),
                names(csaf.get("document"), Set.of("title", "category", "lang")));
        assertEquals(List.of("title", "cve"), names(csaf.get("vulnerabilities").get(0), Set.of("title", "cve")));
    }

    private static void assertSecondOrder(JsonNode csaf) {
        assertEquals(List.of("document", "vulnerabilities"), names(csaf, Set.of("vulnerabilities", "document")));
        assertEquals(List.of("lang", "category", "title"),
                names(csaf.get("document"), Set.of("title", "category", "lang")));
        assertEquals(List.of("cve", "title"), names(csaf.get("vulnerabilities").get(0), Set.of("title", "cve")));
    }

    /** The names of the object's members that are in the given set, in document order (the service adds others). */
    private static List<String> names(JsonNode node, Set<String> only) {
        return node.properties().stream().map(Map.Entry::getKey).filter(only::contains).toList();
    }
}
