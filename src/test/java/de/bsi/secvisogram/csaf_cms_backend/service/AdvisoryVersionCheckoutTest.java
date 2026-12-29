package de.bsi.secvisogram.csaf_cms_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

import de.bsi.secvisogram.csaf_cms_backend.PostgreSQLExtension;
import de.bsi.secvisogram.csaf_cms_backend.config.CsafRoles;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafExceptionKey;
import de.bsi.secvisogram.csaf_cms_backend.model.WorkflowState;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryResponse;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * Listing and reading the stored (replaced) versions of an advisory.
 */
@SpringBootTest(properties = {"csaf.workflow.allowOwnDocumentsApproved=true"})
@ExtendWith(PostgreSQLExtension.class)
@DirtiesContext
@SpringJUnitConfig
public class AdvisoryVersionCheckoutTest {

    private static final String PAST = "2022-09-08T12:33:45.678Z";
    private static final String FUTURE = "2999-01-01T00:00:00.000Z";

    @Autowired
    private AdvisoryService advisoryService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @WithMockUser(username = "manager", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUTHOR,
            CsafRoles.ROLE_EDITOR, CsafRoles.ROLE_PUBLISHER})
    public void newDraftKeepsThePublishedVersionReadable() throws Exception {

        try (final MockedStatic<ValidatorServiceClient> validatorMock = mockValidCsaf()) {

            IdAndRevision imported = importAdvisory("1.0.0", "First");
            UUID advisoryId = UUID.fromString(imported.getId());
            assertTrue(advisoryService.getAdvisoryVersions(advisoryId).isEmpty(),
                    "the current version is not a stored version");

            advisoryService.createNewCsafDocumentVersion(imported.getId(), imported.getRevision());

            List<AdvisoryVersionInformationResponse> versions = advisoryService.getAdvisoryVersions(advisoryId);
            assertEquals(1, versions.size());
            AdvisoryVersionInformationResponse info = versions.get(0);
            assertNotEquals(imported.getId(), info.versionId());
            assertEquals(imported.getId(), info.advisoryId());
            assertEquals("1.0.0", info.trackingVersion());
            assertEquals("ID-1", info.documentTrackingId());
            assertEquals("First", info.title());
            assertEquals(WorkflowState.Published, info.workflowState());
            assertEquals("manager", info.owner());
            assertEquals(PAST, info.currentReleaseDate());
            assertNotNull(info.createdAt());

            AdvisoryResponse version = advisoryService.getAdvisoryVersion(UUID.fromString(info.versionId()));
            assertEquals(imported.getId(), version.getAdvisoryId(), "a version names the advisory it belongs to");
            assertEquals(WorkflowState.Published, version.getWorkflowState());
            assertEquals("1.0.0", trackingVersionOf(version));
            assertEquals("First", version.getTitle());
            assertEquals("ID-1", version.getDocumentTrackingId());
            assertFalse(version.isChangeable());
            assertFalse(version.isDeletable());
            assertFalse(version.isCanCreateVersion());
            assertTrue(version.getAllowedStateChanges().isEmpty());
            assertNull(version.getRevision());

            AdvisoryResponse live = advisoryService.getAdvisory(imported.getId());
            assertEquals(WorkflowState.Draft, live.getWorkflowState());
            assertNotEquals("1.0.0", trackingVersionOf(live));
        }
    }

    @Test
    @WithMockUser(username = "manager", authorities = {CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_PUBLISHER})
    public void importedVersionsAreListedNewestFirst() throws Exception {

        try (final MockedStatic<ValidatorServiceClient> validatorMock = mockValidCsaf()) {

            IdAndRevision imported = importAdvisory("1.0.0", "First");
            importAdvisory("1.1.0", "Second");
            importAdvisory("2.0.0", "Third");

            List<AdvisoryVersionInformationResponse> versions =
                    advisoryService.getAdvisoryVersions(UUID.fromString(imported.getId()));
            assertEquals(List.of("1.1.0", "1.0.0"),
                    versions.stream().map(AdvisoryVersionInformationResponse::trackingVersion).toList());
            assertEquals("Second", advisoryService.getAdvisoryVersion(UUID.fromString(versions.get(0).versionId()))
                    .getCsaf().at("/document/title").asString());
        }
    }

    @Test
    @WithMockUser(username = "reader", authorities = {CsafRoles.ROLE_REGISTERED})
    public void registeredUserReadsThePublishedVersionOfADraft() throws Exception {

        UUID advisoryId = insertAdvisory("ID-1");
        UUID versionId = insertVersion(advisoryId, "ID-1", PAST);
        insertVersion(insertAdvisory("ID-2"), "ID-2", PAST);

        assertEquals(List.of(versionId.toString()), versionIds(advisoryId), "only the versions of this advisory");
        assertEquals("1.0.0", trackingVersionOf(advisoryService.getAdvisoryVersion(versionId)));
        CsafException draft = assertThrows(CsafException.class,
                () -> advisoryService.getAdvisory(advisoryId.toString()));
        assertEquals(CsafExceptionKey.NoPermissionForAdvisory, draft.getExceptionKey());
    }

    @Test
    @WithMockUser(username = "reader", authorities = {CsafRoles.ROLE_REGISTERED})
    public void versionWithFutureReleaseDateIsHiddenFromRegisteredUser() throws Exception {

        UUID advisoryId = insertAdvisory("ID-1");
        UUID versionId = insertVersion(advisoryId, "ID-1", FUTURE);

        assertTrue(versionIds(advisoryId).isEmpty());
        CsafException ex = assertThrows(CsafException.class, () -> advisoryService.getAdvisoryVersion(versionId));
        assertEquals(CsafExceptionKey.NoPermissionForAdvisory, ex.getExceptionKey());
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getRecommendedHttpState());
    }

    @Test
    @WithMockUser(username = "auditor", authorities = {CsafRoles.ROLE_AUDITOR})
    public void auditorReadsVersionWithFutureReleaseDate() throws Exception {

        UUID advisoryId = insertAdvisory("ID-1");
        UUID versionId = insertVersion(advisoryId, "ID-1", FUTURE);

        assertEquals(List.of(versionId.toString()), versionIds(advisoryId));
        assertEquals(FUTURE, advisoryService.getAdvisoryVersion(versionId).getCurrentReleaseDate());
    }

    @Test
    @WithMockUser(username = "reader", authorities = {CsafRoles.ROLE_REGISTERED})
    public void unknownIdsAreNotFound() {

        UUID advisoryId = insertAdvisory("ID-1");
        UUID versionId = insertVersion(advisoryId, "ID-1", PAST);

        // each endpoint takes only its own kind of ID
        CsafException list = assertThrows(CsafException.class, () -> advisoryService.getAdvisoryVersions(versionId));
        assertEquals(CsafExceptionKey.AdvisoryNotFound, list.getExceptionKey());
        assertEquals(HttpStatus.NOT_FOUND, list.getRecommendedHttpState());
        CsafException single = assertThrows(CsafException.class, () -> advisoryService.getAdvisoryVersion(advisoryId));
        assertEquals(CsafExceptionKey.AdvisoryVersionNotFound, single.getExceptionKey());
        assertEquals(HttpStatus.NOT_FOUND, single.getRecommendedHttpState());
    }

    @Test
    @WithMockUser(username = "nobody", authorities = {"ROLE_other"})
    public void userWithoutRoleIsDenied() {

        assertThrows(AccessDeniedException.class, () -> advisoryService.getAdvisoryVersions(UUID.randomUUID()));
        assertThrows(AccessDeniedException.class, () -> advisoryService.getAdvisoryVersion(UUID.randomUUID()));
    }

    private static MockedStatic<ValidatorServiceClient> mockValidCsaf() {

        MockedStatic<ValidatorServiceClient> validatorMock = Mockito.mockStatic(ValidatorServiceClient.class);
        validatorMock.when(() -> ValidatorServiceClient.isCsafValid(any(), any())).thenReturn(Boolean.TRUE);
        return validatorMock;
    }

    private List<String> versionIds(UUID advisoryId) throws CsafException {
        return advisoryService.getAdvisoryVersions(advisoryId).stream()
                .map(AdvisoryVersionInformationResponse::versionId).toList();
    }

    private IdAndRevision importAdvisory(String version, String title) throws Exception {
        return advisoryService.importAdvisory(new JsonMapper().readTree(csaf("ID-1", version, title, PAST)));
    }

    /** Inserts the draft of another user. */
    private UUID insertAdvisory(String trackingId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO advisories (id, owner, updated_by, workflow_state, csaf) "
                + "VALUES (?, 'author1', 'author1', 'Draft', ?)", id, csaf(trackingId, "1.0.1-1", "Draft", PAST));
        return id;
    }

    private UUID insertVersion(UUID advisoryId, String trackingId, String releaseDate) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO advisory_versions (id, advisory_id, owner, workflow_state, csaf, versioning_type) "
                + "VALUES (?, ?, 'author1', 'Published', ?, 'Semantic')", id, advisoryId,
                csaf(trackingId, "1.0.0", "Old", releaseDate));
        return id;
    }

    private static String trackingVersionOf(AdvisoryResponse advisory) {
        return advisory.getCsaf().at("/document/tracking/version").asString();
    }

    private static String csaf(String trackingId, String version, String title, String releaseDate) {
        return """
                {"document": {"category": "csaf_base", "csaf_version": "2.0", "title": "%s",
                  "distribution": {"tlp": {"label": "WHITE"}},
                  "publisher": {"category": "other", "name": "Tester", "namespace": "https://example.com"},
                  "tracking": {"id": "%s", "version": "%s", "status": "final", "current_release_date": "%s",
                    "initial_release_date": "%s",
                    "revision_history": [{"number": "%s", "date": "%s", "summary": "s"}]}}}"""
                .formatted(title, trackingId, version, releaseDate, releaseDate, version, releaseDate);
    }
}
