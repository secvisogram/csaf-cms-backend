package de.bsi.secvisogram.csaf_cms_backend.service;

import static de.bsi.secvisogram.csaf_cms_backend.service.AdvisoryService.CURRENT_VERSION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

import de.bsi.secvisogram.csaf_cms_backend.PostgreSQLExtension;
import de.bsi.secvisogram.csaf_cms_backend.config.CsafRoles;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafExceptionKey;
import de.bsi.secvisogram.csaf_cms_backend.model.WorkflowState;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryDiffResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryVersionInformationResponse;
import de.bsi.secvisogram.csaf_cms_backend.validator.ValidatorServiceClient;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Differences between the versions of an advisory.
 */
@SpringBootTest(properties = {"csaf.workflow.allowOwnDocumentsApproved=true"})
@ExtendWith(PostgreSQLExtension.class)
@DirtiesContext
@SpringJUnitConfig
public class AdvisoryDiffTest {

    @Autowired
    private AdvisoryService advisoryService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @WithMockUser(username = "manager", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_PUBLISHER})
    public void comparesImportedVersions() throws Exception {

        try (final MockedStatic<ValidatorServiceClient> validatorMock =
                Mockito.mockStatic(ValidatorServiceClient.class)) {
            validatorMock.when(() -> ValidatorServiceClient.isCsafValid(any(), any())).thenReturn(Boolean.TRUE);

            // each import replaces the previous version: 1.0.0 and 1.1.0 become stored versions, 2.0.0 is current
            UUID advisoryId = UUID.fromString(importAdvisory("1.0.0", "First"));
            importAdvisory("1.1.0", "Second");
            importAdvisory("2.0.0", "Third");
            // the list is newest first
            List<AdvisoryVersionInformationResponse> versions = advisoryService.getAdvisoryVersions(advisoryId);
            String second = versions.get(0).versionId();
            String first = versions.get(1).versionId();

            // stored version -> stored version
            AdvisoryDiffResponse stored = advisoryService.getAdvisoryDiff(advisoryId, first, second);
            assertEquals(advisoryId.toString(), stored.advisoryId());
            assertEquals("1.0.0", stored.from().trackingVersion());
            assertEquals("1.1.0", stored.to().trackingVersion());
            assertTrue(stored.operations().contains(replace("/document/title", "First", "Second")));
            assertTrue(stored.operations().contains(replace("/document/tracking/version", "1.0.0", "1.1.0")));

            // stored version -> current version
            AdvisoryDiffResponse current = advisoryService.getAdvisoryDiff(advisoryId, second, CURRENT_VERSION);
            assertEquals("2.0.0", current.to().trackingVersion());
            assertTrue(current.operations().contains(replace("/document/title", "Second", "Third")));
        }
    }

    @Test
    @WithMockUser(username = "auditor", authorities = {CsafRoles.ROLE_AUDITOR})
    public void bothDirectionsIgnoringCommentIds() throws Exception {

        // current version: title "Draft", contains a comment ID; stored version: title "Old", no comment ID
        UUID advisoryId = insertAdvisory("ID-1");
        String versionId = insertVersion(advisoryId).toString();

        // stored -> current: the title is the only change, the comment ID is not reported
        AdvisoryDiffResponse forward = advisoryService.getAdvisoryDiff(advisoryId, versionId, CURRENT_VERSION);
        assertEquals(new AdvisoryDiffResponse.ComparedVersion(versionId, "1.0.0", "2022-09-08T12:33:45.678Z",
                WorkflowState.Published), forward.from());
        assertEquals(new AdvisoryDiffResponse.ComparedVersion(CURRENT_VERSION, "1.0.0", "2022-09-08T12:33:45.678Z",
                WorkflowState.Draft), forward.to());
        assertEquals(List.of(replace("/document/title", "Old", "Draft")), forward.operations());

        // current -> stored: the same change the other way round
        assertEquals(List.of(replace("/document/title", "Draft", "Old")),
                advisoryService.getAdvisoryDiff(advisoryId, CURRENT_VERSION, versionId).operations());
        // a version compared with itself has no changes
        assertTrue(advisoryService.getAdvisoryDiff(advisoryId, versionId, versionId).operations().isEmpty());
        assertTrue(advisoryService.getAdvisoryDiff(advisoryId, CURRENT_VERSION, CURRENT_VERSION).operations()
                .isEmpty());
        // the comment ID was only removed from a copy
        assertEquals("node-1", advisoryService.getAdvisory(advisoryId.toString()).getCsaf()
                .at("/document/nodeId").asString(), "the diff does not change the advisory");
    }

    @Test
    @WithMockUser(username = "reader", authorities = {CsafRoles.ROLE_REGISTERED})
    public void bothVersionsMustBeViewable() throws Exception {

        // the reader may view the published stored version, but not the current one, a draft of author1
        UUID advisoryId = insertAdvisory("ID-1");
        String versionId = insertVersion(advisoryId).toString();

        // one side that is not viewable is enough to fail, no matter which one
        assertFailsDiff(advisoryId, versionId, CURRENT_VERSION, CsafExceptionKey.NoPermissionForAdvisory,
                HttpStatus.UNAUTHORIZED);
        assertFailsDiff(advisoryId, CURRENT_VERSION, versionId, CsafExceptionKey.NoPermissionForAdvisory,
                HttpStatus.UNAUTHORIZED);
    }

    @Test
    @WithMockUser(username = "auditor", authorities = {CsafRoles.ROLE_AUDITOR})
    public void invalidAndUnknownReferences() {

        UUID advisoryId = insertAdvisory("ID-1");
        String versionOfOther = insertVersion(insertAdvisory("ID-2")).toString();

        // unknown advisory
        assertFailsDiff(UUID.randomUUID(), CURRENT_VERSION, CURRENT_VERSION, CsafExceptionKey.AdvisoryNotFound,
                HttpStatus.NOT_FOUND);
        // unknown version
        assertFailsDiff(advisoryId, UUID.randomUUID().toString(), CURRENT_VERSION,
                CsafExceptionKey.AdvisoryVersionNotFound, HttpStatus.NOT_FOUND);
        // existing version, but of another advisory
        assertFailsDiff(advisoryId, versionOfOther, CURRENT_VERSION, CsafExceptionKey.AdvisoryVersionNotFound,
                HttpStatus.NOT_FOUND);
        // neither an ID nor 'current': a version number is not accepted
        assertFailsDiff(advisoryId, CURRENT_VERSION, "1.0.0", CsafExceptionKey.InvalidVersionReference,
                HttpStatus.BAD_REQUEST);
    }

    @Test
    @WithMockUser(username = "nobody", authorities = {"ROLE_other"})
    public void userWithoutRoleIsDenied() {

        assertThrows(AccessDeniedException.class,
                () -> advisoryService.getAdvisoryDiff(UUID.randomUUID(), CURRENT_VERSION, CURRENT_VERSION));
    }

    /** Expects that comparing the two versions fails with the given error. */
    private void assertFailsDiff(UUID advisoryId, String from, String to, CsafExceptionKey key, HttpStatus status) {

        CsafException ex = assertThrows(CsafException.class,
                () -> advisoryService.getAdvisoryDiff(advisoryId, from, to));
        assertEquals(key, ex.getExceptionKey());
        assertEquals(status, ex.getRecommendedHttpState());
    }

    /** The operation expected in the result when a value changes. */
    private static JsonNode replace(String path, String from, String to) {
        return new JsonMapper().createObjectNode().put("op", "replace").put("fromValue", from).put("path", path)
                .put("value", to);
    }

    private String importAdvisory(String version, String title) throws Exception {
        return advisoryService.importAdvisory(new JsonMapper().readTree(csaf("ID-1", version, title, ""))).getId();
    }

    /** Inserts a current version directly: title "Draft", a draft of author1 that contains a comment ID. */
    private UUID insertAdvisory(String trackingId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO advisories (id, owner, updated_by, workflow_state, csaf) "
                        + "VALUES (?, 'author1', 'author1', 'Draft', ?)", id,
                csaf(trackingId, "1.0.0", "Draft", "\"nodeId\": \"node-1\","));
        return id;
    }

    /** Inserts a stored version directly: title "Old", published, owned by author1. */
    private UUID insertVersion(UUID advisoryId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO advisory_versions (id, advisory_id, owner, workflow_state, csaf, versioning_type) "
                + "VALUES (?, ?, 'author1', 'Published', ?, 'Semantic')", id, advisoryId,
                csaf("ID-1", "1.0.0", "Old", ""));
        return id;
    }

    private static String csaf(String trackingId, String version, String title, String additionalProperty) {
        String date = "2022-09-08T12:33:45.678Z";
        return """
                {"document": {%s "category": "csaf_base", "csaf_version": "2.0", "title": "%s",
                  "publisher": {"category": "other", "name": "Tester", "namespace": "https://example.com"},
                  "tracking": {"id": "%s", "version": "%s", "status": "final", "current_release_date": "%s",
                    "initial_release_date": "%s",
                    "revision_history": [{"number": "%s", "date": "%s", "summary": "s"}]}}}"""
                .formatted(additionalProperty, title, trackingId, version, date, date, version, date);
    }
}
