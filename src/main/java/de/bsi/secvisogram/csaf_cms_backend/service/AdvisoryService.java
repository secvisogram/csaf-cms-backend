package de.bsi.secvisogram.csaf_cms_backend.service;

import de.bsi.secvisogram.csaf_cms_backend.config.CsafConfiguration;
import de.bsi.secvisogram.csaf_cms_backend.config.CsafRoles;
import de.bsi.secvisogram.csaf_cms_backend.db.DatabaseException;
import de.bsi.secvisogram.csaf_cms_backend.db.IdNotFoundException;
import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryListPage;
import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryListProjection;
import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryListQueryService;
import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryListSort;
import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryPageProjection;
import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryVersionListProjection;
import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryVersionProjection;
import de.bsi.secvisogram.csaf_cms_backend.postgres.PostgresRepositoryService;
import de.bsi.secvisogram.csaf_cms_backend.postgres.query.UnsupportedFilterException;
import de.bsi.secvisogram.csaf_cms_backend.postgres.entity.*;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafExceptionKey;
import de.bsi.secvisogram.csaf_cms_backend.json.*;
import de.bsi.secvisogram.csaf_cms_backend.model.*;
import de.bsi.secvisogram.csaf_cms_backend.model.filter.Expression;
import de.bsi.secvisogram.csaf_cms_backend.mustache.JavascriptExporter;
import de.bsi.secvisogram.csaf_cms_backend.rest.request.CreateAdvisoryRequest;
import de.bsi.secvisogram.csaf_cms_backend.rest.request.CreateCommentRequest;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.*;
import de.bsi.secvisogram.csaf_cms_backend.validator.ValidatorServiceClient;
import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static de.bsi.secvisogram.csaf_cms_backend.config.CsafRoles.Role.AUDITOR;
import static de.bsi.secvisogram.csaf_cms_backend.exception.CsafExceptionKey.*;
import static de.bsi.secvisogram.csaf_cms_backend.model.DocumentTrackingStatus.Final;
import static de.bsi.secvisogram.csaf_cms_backend.model.DocumentTrackingStatus.Interim;
import static de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryListQueryService.ALL_ENTRIES;
import static de.bsi.secvisogram.csaf_cms_backend.service.AdvisoryWorkflowUtil.*;
import static java.util.Collections.emptyList;
import static org.springframework.http.HttpStatus.*;

@Service
public class AdvisoryService {

    private static final Logger LOG = LoggerFactory.getLogger(AdvisoryService.class);

    /** References the current version of an advisory where otherwise the ID of a stored version is expected */
    public static final String CURRENT_VERSION = "current";

    @Autowired
    private PostgresRepositoryService postgresService;

    @Autowired
    private AdvisoryListQueryService advisoryListQueryService;

    @Autowired
    private JavascriptExporter javascriptExporter;

    @Autowired
    private PandocService pandocService;

    @Autowired
    private WeasyprintService weasyprintService;

    @Value("${csaf.document.versioning}")
    private String versioningStrategy;

    @Value("${csaf.validation.baseurl}")
    private String validationBaseUrl;

    @Value("${csaf.references.baseurl}")
    private String referencesBaseUrl;

    @Value("${csaf.trackingid.company}")
    private String trackingidCompany;

    @Value("${csaf.trackingid.digits}")
    private String trackingidDigits;

    @Value("${csaf.trackingid.assignment.phase}")
    private String trackingIdAssignmentPhaseValue;

    private TrackingIdAssignmentPhase trackingIdAssignmentPhase;

    @Value("${csaf.references.regeneration}")
    private String selfRefRegenerationModeValue;

    private SelfRefRegenerationMode selfRefRegenerationMode;

    @Autowired
    private CsafConfiguration configuration;

    @PostConstruct
    void validateTrackingIdAssignmentPhase() {
        this.trackingIdAssignmentPhase = parseEnumProperty("csaf.trackingid.assignment.phase",
                this.trackingIdAssignmentPhaseValue, TrackingIdAssignmentPhase.class, TrackingIdAssignmentPhase.RELEASE);
    }

    /**
     * get the tracking id assignment phase
     *
     * @return the tracking id assignment phase
     */
    public TrackingIdAssignmentPhase getTrackingIdAssignmentPhase() {
        return this.trackingIdAssignmentPhase;
    }

    @PostConstruct
    void validateSelfReferenceRegenerationMode() {
        this.selfRefRegenerationMode = parseEnumProperty("csaf.references.regeneration",
                this.selfRefRegenerationModeValue, SelfRefRegenerationMode.class, SelfRefRegenerationMode.INITIAL);
    }

    /**
     * Parse a String-valued configuration property into an enum constant, falling back to a default value if the
     * property does not match any constant.
     *
     * @param propertyName the name of the configuration property, for logging
     * @param rawValue     the raw, unparsed property value
     * @param enumType     the enum type to parse into
     * @param fallback     the value to fall back to
     * @return the parsed enum constant, or {@code fallback} if the raw value is invalid
     */
    private static <E extends Enum<E>> E parseEnumProperty(String propertyName, String rawValue, Class<E> enumType, E fallback) {
        try {
            return Enum.valueOf(enumType, rawValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            LOG.error("Invalid value '{}' for property {}. Allowed values are: {}. Falling back to default value '{}'.",
                    rawValue, propertyName, Arrays.toString(enumType.getEnumConstants()), fallback);
            return fallback;
        }
    }

    /**
     * get the self-reference regeneration mode
     *
     * @return the self-reference regeneration mode
     */
    public SelfRefRegenerationMode getSelfRefRegenerationMode() {
        return this.selfRefRegenerationMode;
    }

    @Autowired
    private BuildProperties buildProperties;

    /**
     * Get the total number of records across all tables (advisories, comments, audit trails, counters).
     * Used primarily by integration tests to verify correct creation/deletion of records.
     *
     * @return total count of all entities in the DB
     */
    public long getDocumentCount() {
        return postgresService.getTotalDocumentCount();
    }

    /**
     * get information on all advisories
     *
     * @return a list of information objects
     */
    @Secured({CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUDITOR})
    public List<AdvisoryInformationResponse> getAdvisoryInformations(String expression)
            throws IOException, CsafException {

        LOG.debug("Start getAdvisoryInformations");
        Authentication credentials = getAuthentication();
        Expression parsedExpr = parseFilterExpression(expression);

        List<AdvisoryInformationResponse> allAdvisories = readAllAdvisories(parsedExpr, credentials);
        for (AdvisoryInformationResponse response : allAdvisories) {
            enrichAdvisory(response, credentials);
        }
        List<AdvisoryInformationResponse> allResponses = new ArrayList<>(allAdvisories);

        if (hasRole(AUDITOR, credentials)) {
            List<AdvisoryInformationResponse> allAdvisoryVersions =
                    readAllAdvisoryVersions(parsedExpr);
            for (AdvisoryInformationResponse response : allAdvisoryVersions) {
                enrichAdvisoryVersion(response);
            }
            allResponses.addAll(allAdvisoryVersions);
        }
        LOG.debug("End getAdvisoryInformations - readAllAdvisories");
        return allResponses;
    }

    /**
     * One page of the advisories the user may see. Unlike {@link #getAdvisoryInformations}, version snapshots are
     * not listed, also not for auditors. Filter and sort accept only fields that are stored as columns.
     *
     * @param expression optional filter expression as JSON, see the list endpoint
     * @param page       zero-based page number
     * @param size       entries per page, at least 1, or {@link AdvisoryListQueryService#ALL_ENTRIES} for all entries
     *                   (then page must be 0)
     * @param sort       sort criteria {@code field} or {@code field,asc|desc}; empty sorts by lastUpdated, newest first
     * @throws CsafException BAD_REQUEST for an unsupported filter, sort field or page parameter
     */
    @Secured({CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUDITOR})
    @Transactional(readOnly = true)
    public AdvisoryPageResponse getAdvisoryPage(String expression, int page, int size, List<String> sort)
            throws CsafException {

        if (page < 0 || (size < 1 && size != ALL_ENTRIES)) {
            throw new CsafException("page must be >= 0 and size >= 1, or size " + ALL_ENTRIES + " for all entries",
                    InvalidListParameter, BAD_REQUEST);
        }
        if (size == ALL_ENTRIES && page != 0) {
            throw new CsafException("size " + ALL_ENTRIES + " reads all entries, so page must be 0",
                    InvalidListParameter, BAD_REQUEST);
        }
        List<AdvisoryListSort> sortCriteria = AdvisoryListSort.parse(sort);
        Authentication credentials = getAuthentication();
        Expression parsedExpr = parseFilterExpression(expression);

        AdvisoryListPage result;
        try {
            result = advisoryListQueryService.findAdvisoryPage(parsedExpr, sortCriteria, page, size, credentials);
        } catch (UnsupportedFilterException ex) {
            throw new CsafException("Invalid filter expression: " + ex.getMessage(), InvalidFilterExpression,
                    BAD_REQUEST);
        }

        List<AdvisoryInformationPageResponse> items = new ArrayList<>();
        for (AdvisoryPageProjection projection : result.advisories()) {
            AdvisoryInformationPageResponse response = toAdvisoryInformationPageResponse(projection);
            enrichAdvisory(response, credentials);
            items.add(response);
        }
        return new AdvisoryPageResponse(items, page, size, result.total());
    }

    private Expression parseFilterExpression(String expression) throws CsafException {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        try {
            return AdvisorySearchUtil.json2Expression(expression);
        } catch (Exception e) {
            throw new CsafException("Invalid filter expression", InvalidFilterExpression, BAD_REQUEST);
        }
    }

    private List<AdvisoryInformationResponse> readAllAdvisories(
            Expression parsedExpr,
            Authentication credentials) {

        return advisoryListQueryService.findAdvisories(parsedExpr, credentials).stream()
                .map(this::toAdvisoryInformationResponse)
                .toList();
    }

    private AdvisoryInformationResponse toAdvisoryInformationResponse(AdvisoryListProjection projection) {
        return fillAdvisoryInformationResponse(new AdvisoryInformationResponse(projection.advisoryId()), projection);
    }

    private static <T extends AdvisoryInformationResponse> T fillAdvisoryInformationResponse(
            T response, AdvisoryListProjection projection) {
        response.setWorkflowState(projection.workflowState());
        response.setOwner(projection.owner());
        response.setRevision(String.valueOf(projection.version()));
        response.setDocumentTrackingId(projection.documentTrackingId());
        response.setTitle(projection.title());
        response.setCurrentReleaseDate(projection.currentReleaseDate());
        response.setLastUpdated(projection.lastUpdated());
        response.setLastUpdatedBy(projection.lastUpdatedBy());
        response.setCreatedAt(projection.createdAt());
        return response;
    }

    private static AdvisoryInformationPageResponse toAdvisoryInformationPageResponse(
            AdvisoryPageProjection projection) {
        AdvisoryInformationPageResponse response = fillAdvisoryInformationResponse(
                new AdvisoryInformationPageResponse(projection.base().advisoryId()), projection.base());
        response.setTrackingVersion(projection.trackingVersion());
        response.setTrackingStatus(projection.trackingStatus());
        response.setCategory(projection.category());
        response.setTlp(projection.tlp());
        response.setInitialReleaseDate(projection.initialReleaseDate());
        response.setPublisherName(projection.publisherName());
        response.setCsafVersion(projection.csafVersion());
        response.setRevisionHistoryLength(projection.revisionHistoryLength());
        response.setCvssV2Score(projection.cvssV2Score());
        response.setCvssV3Score(projection.cvssV3Score());
        response.setCvssV4Score(projection.cvssV4Score());
        response.setCritical(projection.critical());
        response.setCves(projection.cves());
        response.setVulnerabilityIds(projection.vulnerabilityIds());
        response.setAliases(projection.aliases());
        return response;
    }

    private List<AdvisoryInformationResponse> readAllAdvisoryVersions(Expression parsedExpr) {

        // Advisory versions are immutable snapshots in the advisory_versions table,
        // created each time a new version cycle begins via createNewCsafDocumentVersion.
        return advisoryListQueryService.findAdvisoryVersions(parsedExpr).stream()
                .map(this::toAdvisoryVersionInformationResponse)
                .toList();
    }

    private AdvisoryInformationResponse toAdvisoryVersionInformationResponse(
            AdvisoryVersionListProjection projection) {

        AdvisoryInformationResponse response = new AdvisoryInformationResponse(projection.id());
        response.setWorkflowState(projection.workflowState());
        response.setOwner(projection.owner());
        response.setDocumentTrackingId(projection.documentTrackingId());
        response.setTitle(projection.title());
        response.setCurrentReleaseDate(projection.currentReleaseDate());
        return response;
    }

    private void enrichAdvisory(AdvisoryInformationResponse response, Authentication credentials) {
        response.setDeletable(canDeleteAdvisory(response, credentials));
        response.setChangeable(canChangeAdvisory(response, credentials));
        response.setAllowedStateChanges(getAllowedStates(response, credentials));
        response.setCanCreateVersion(canCreateNewVersion(response, credentials));
    }

    private void enrichAdvisoryVersion(AdvisoryInformationResponse response) {
        response.setDeletable(false);
        response.setChangeable(false);
        response.setAllowedStateChanges(emptyList());
        response.setCanCreateVersion(false);
    }

    private List<WorkflowState> getAllowedStates(AdvisoryInformationResponse response,
                                                 Authentication credentials) {

        final var allowOwnDocumentsApproved = configuration.getWorkflow().isAllowOwnDocumentsApproved();
        return Arrays.stream(WorkflowState.values())
                .filter(state -> AdvisoryWorkflowUtil.canChangeWorkflow(
                        response, state, credentials, allowOwnDocumentsApproved))
                .collect(Collectors.toList());
    }

    /**
     * Adds an advisory to the system
     *
     * @param newCsafJson the advisory as JSON String
     * @return a tuple of assigned id as UUID and the current revision for concurrent control
     */
    @Secured({CsafRoles.ROLE_AUTHOR})
    public IdAndRevision addAdvisory(CreateAdvisoryRequest newCsafJson) throws IOException, CsafException {

        LOG.debug("addAdvisory");
        Authentication credentials = getAuthentication();
        return addAdvisoryForCredentials(newCsafJson, credentials);
    }

    @Transactional
    IdAndRevision addAdvisoryForCredentials(CreateAdvisoryRequest newCsafJson, Authentication credentials)
            throws IOException, CsafException {

        if (newCsafJson.getSummary() == null || newCsafJson.getSummary().isBlank()) {
            throw new CsafException("Summary must not be empty", SummaryInHistoryEmpty, BAD_REQUEST);
        }

        AdvisoryWrapper emptyAdvisory = AdvisoryWrapper.createInitialEmptyAdvisoryForUser(credentials.getName());
        AdvisoryWrapper newAdvisoryNode = AdvisoryWrapper.createNewFromCsaf(newCsafJson, credentials.getName(),
                this.versioningStrategy);
        newAdvisoryNode.setDocumentTrackingGeneratorEngineName(buildProperties.getName());
        newAdvisoryNode.setDocumentTrackingGeneratorEngineVersion(buildProperties.getVersion());

        newAdvisoryNode.removeAllRevisionHistoryElements();
        String timestampNow = getCurrentTimestamp();
        newAdvisoryNode.addRevisionHistoryElement(newCsafJson, timestampNow);
        if (newAdvisoryNode.currentReleaseDateIsNotSetOrInPast(timestampNow)) {
            newAdvisoryNode.setDocumentTrackingCurrentReleaseDate(timestampNow);
        }

        if (this.trackingIdAssignmentPhase == TrackingIdAssignmentPhase.DRAFT) {
            setFinalTrackingId(newAdvisoryNode);
        } else {
            addTemporaryTrackingId(newAdvisoryNode);
        }

        // Persist advisory (ID generated by @GeneratedValue)
        AdvisoryEntity entity = EntityConverter.toEntity(newAdvisoryNode, null);
        AdvisoryEntity saved = postgresService.saveAdvisory(entity, credentials.getName());

        // Persist audit trail (document diff)
        AdvisoryAuditTrailDiffWrapper diffWrapper =
                AdvisoryAuditTrailDiffWrapper.createNewFromAdvisories(emptyAdvisory, newAdvisoryNode);
        AuditTrailDocumentEntity auditEntity = EntityConverter.toAuditTrailDocumentEntity(
                saved,
                credentials.getName(),
                ChangeType.Create,
                diffWrapper.getDiffPatch(),
                diffWrapper.getOldDocVersion(),
                diffWrapper.getDocVersion()
        );
        postgresService.saveAuditTrailDocument(auditEntity);

        return new IdAndRevision(saved.getId().toString(), String.valueOf(saved.getVersion()));
    }

    /**
     * Import an advisory to the system for an authenticated user
     *
     * @param newCsafJson the advisory as JSON
     * @return a tuple of assigned id as UUID and the current revision for concurrent control
     * @throws JacksonException if the given JSON string is not valid
     * @throws DatabaseException when an existing advisory could not be updated with a newer version
     */
    @Secured({CsafRoles.ROLE_PUBLISHER})
    public IdAndRevision importAdvisory(JsonNode newCsafJson) throws IOException, DatabaseException, CsafException {

        LOG.debug("importAdvisory");
        Authentication credentials = getAuthentication();
        return importAdvisoryForCredentials(newCsafJson, credentials);
    }

    IdAndRevision importAdvisoryForCredentials(JsonNode nodeToImport, Authentication credentials)
            throws IOException, DatabaseException, CsafException {
        return importAdvisoryForUser(nodeToImport, credentials.getName());
    }

    /**
     * Import an advisory to the system for a system user.
     * Should only be used for imports on application startup.
     *
     * @param nodeToImport the advisory as JSON
     * @return a tuple of ID and revision of the imported advisory
     * @throws IOException       when there are errors reading a file
     * @throws DatabaseException when an existing advisory could not be updated with a newer version
     * @throws CsafException     when there are errors processing the advisory
     *                           this could be invalid CSAF documents, importing a duplicate, importing a version that
     *                           is not newer than the existing one or importing an advisory which is not in interim or
     *                           final status
     */
    public IdAndRevision importAdvisoryForSystem(JsonNode nodeToImport)
            throws IOException, DatabaseException, CsafException {
        return importAdvisoryForUser(nodeToImport, "_SYSTEM_IMPORT_");
    }

    @Transactional
    IdAndRevision importAdvisoryForUser(JsonNode nodeToImport, String userName)
            throws IOException, DatabaseException, CsafException {

        if (!ValidatorServiceClient.isCsafValid(this.validationBaseUrl, nodeToImport)) {
            throw new CsafException("Advisory is no valid CSAF document",
                    AdvisoryValidationError, HttpStatus.UNPROCESSABLE_CONTENT);
        }
        AdvisoryWrapper newAdvisoryNode = AdvisoryWrapper.importNewFromCsaf(nodeToImport, userName);

        String documentTrackingStatus = newAdvisoryNode.getDocumentTrackingStatus();
        if (!documentTrackingStatus.equals(Interim.getCsafValue())
                && !documentTrackingStatus.equals(Final.getCsafValue())) {
            throw new CsafException("Advisory is not in state final or interim",
                    AdvisoryValidationError, HttpStatus.UNPROCESSABLE_CONTENT);
        }

        String trackingId = newAdvisoryNode.getDocumentTrackingId();
        Optional<AdvisoryEntity> existingEntity = postgresService.findAdvisoryByTrackingId(trackingId);
        if (existingEntity.isPresent()) {
            return importNewVersionOfAdvisory(existingEntity.get(), newAdvisoryNode, userName);
        }
        return importInitialVersionOfAdvisory(newAdvisoryNode, userName);
    }

    private IdAndRevision importInitialVersionOfAdvisory(AdvisoryWrapper newAdvisoryNode, String userName)
            throws IOException, CsafException {

        AdvisoryWrapper emptyAdvisory = AdvisoryWrapper.createInitialEmptyAdvisoryForUser(userName);

        // Persist advisory (ID generated by @GeneratedValue)
        AdvisoryEntity entity = EntityConverter.toEntity(newAdvisoryNode, null);
        AdvisoryEntity saved;
        try {
            saved = postgresService.saveAdvisory(entity, userName);
        } catch (DataIntegrityViolationException e) {
            // in case of race condition the unique index on tracking-id would be the one avoiding inserting
            // CSAF doc with duplicated tracking-id
            throw new CsafException("Trying to import a duplicate advisory (identical tracking ID)",
                    DuplicateImport, UNPROCESSABLE_CONTENT);
        }

        // Persist audit trail
        AdvisoryAuditTrailDiffWrapper diffWrapper =
                AdvisoryAuditTrailDiffWrapper.createNewFromAdvisories(emptyAdvisory, newAdvisoryNode);
        AuditTrailDocumentEntity auditEntity = EntityConverter.toAuditTrailDocumentEntity(
                saved,
                userName,
                ChangeType.Create,
                diffWrapper.getDiffPatch(),
                diffWrapper.getOldDocVersion(),
                diffWrapper.getDocVersion()
        );
        postgresService.saveAuditTrailDocument(auditEntity);

        return new IdAndRevision(saved.getId().toString(), String.valueOf(saved.getVersion()));
    }

    private IdAndRevision importNewVersionOfAdvisory(AdvisoryEntity existingEntity, AdvisoryWrapper newAdvisoryNode,
            String userName) throws IOException, CsafException {

        AdvisoryWrapper existingAdvisory = EntityConverter.toWrapper(existingEntity);
        checkIsNewerVersionOfAdvisory(existingAdvisory, newAdvisoryNode);

        // keep a copy of the version that is replaced before the imported one takes its place
        AdvisoryWrapper advisoryVersionBackup = AdvisoryWrapper.createVersionFrom(existingAdvisory);
        postgresService.saveAdvisoryVersion(EntityConverter.toVersionEntity(advisoryVersionBackup, existingEntity));

        AdvisoryWrapper newVersionNode = AdvisoryWrapper.importNewVersionOf(existingAdvisory, newAdvisoryNode);
        AdvisoryEntity saved = postgresService.saveAdvisory(
                EntityConverter.toEntity(newVersionNode, existingEntity), userName);

        AdvisoryAuditTrailDiffWrapper diffWrapper =
                AdvisoryAuditTrailDiffWrapper.createNewFromAdvisories(existingAdvisory, newVersionNode);
        AuditTrailDocumentEntity auditEntity = EntityConverter.toAuditTrailDocumentEntity(
                saved,
                userName,
                ChangeType.Update,
                diffWrapper.getDiffPatch(),
                diffWrapper.getOldDocVersion(),
                diffWrapper.getDocVersion()
        );
        postgresService.saveAuditTrailDocument(auditEntity);

        return new IdAndRevision(saved.getId().toString(), String.valueOf(saved.getVersion()));
    }

    /**
     * Check whether the advisory to import can replace the given existing advisory as a newer version of it
     *
     * @param existingAdvisory the advisory that is already in the system
     * @param newAdvisoryNode  the advisory to import
     * @throws CsafException when the advisory to import is not a newer version of the existing advisory
     */
    private void checkIsNewerVersionOfAdvisory(AdvisoryWrapper existingAdvisory, AdvisoryWrapper newAdvisoryNode)
            throws CsafException {

        WorkflowState existingWorkflowState = existingAdvisory.getWorkflowState();
        if (existingWorkflowState != WorkflowState.Published) {
            throw new CsafException("The existing advisory is in state " + existingWorkflowState
                    + " and cannot be replaced by an import, only a published advisory can be superseded",
                    AdvisoryNotPublished, UNPROCESSABLE_ENTITY);
        }

        String trackingId = newAdvisoryNode.getDocumentTrackingId();
        String existingVersion = existingAdvisory.getDocumentTrackingVersion();
        String newVersion = newAdvisoryNode.getDocumentTrackingVersion();
        if (existingVersion.isBlank() || newVersion.isBlank()) {
            throw new CsafException("Trying to import a duplicate advisory (identical tracking ID " + trackingId
                    + "), the advisory in the system or the document to import has no tracking version",
                    DuplicateImport, UNPROCESSABLE_ENTITY);
        }
        if (existingVersion.equals(newVersion)) {
            throw new CsafException("Trying to import a duplicate advisory, version " + newVersion + " of "
                    + trackingId + " is already in the system", DuplicateImport, UNPROCESSABLE_ENTITY);
        }

        Versioning existingVersioning = existingAdvisory.getVersioningStrategy();
        VersioningType newVersioningType = Versioning.detectStrategy(newVersion).getVersioningType();
        if (existingVersioning.getVersioningType() != newVersioningType) {
            throw new CsafException("The advisory to import uses " + newVersioningType + " versioning, but "
                    + trackingId + " in the system is at version " + existingVersion + " and uses "
                    + existingVersioning.getVersioningType() + " versioning",
                    ImportVersioningTypeMismatch, UNPROCESSABLE_ENTITY);
        }

        int versionComparison;
        try {
            versionComparison = existingVersioning.compareVersions(newVersion, existingVersion);
        } catch (RuntimeException versionError) {
            throw new CsafException("Version " + newVersion + " of the advisory to import cannot be compared to"
                    + " version " + existingVersion + " of " + trackingId + " already in the system",
                    OutdatedImport, UNPROCESSABLE_ENTITY);
        }
        if (versionComparison <= 0) {
            throw new CsafException("Version " + newVersion + " of " + trackingId + " is not newer than version "
                    + existingVersion + " already in the system", OutdatedImport, UNPROCESSABLE_ENTITY);
        }
    }

    /**
     * Insert a temporary tracking id in the advisory
     *
     * @param newAdvisoryNode node to set the id
     * @throws CsafException error creating counter
     */
    void addTemporaryTrackingId(AdvisoryWrapper newAdvisoryNode) throws CsafException {

        long sequentialNumber = getNewTrackingIdCounter(TrackingIdCounter.TMP_OBJECT_ID);
        newAdvisoryNode.setTemporaryTrackingId(this.trackingidCompany, this.trackingidDigits, sequentialNumber);
    }

    /**
     * Get the next unique tracking id from the db for the given counterId.
     *
     * @param counterId id of the counter
     * @return next id
     * @throws CsafException error creating counter
     */
    long getNewTrackingIdCounter(String counterId) throws CsafException {

        try {
            return postgresService.incrementAndGetCounter(counterId);
        } catch (Exception ex) {
            throw new CsafException("Error create new counter for tracking Id",
                    ErrorCreatingTrackingIdCounter, INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * get a specific advisory
     *
     * @param advisoryId the ID of the advisory to get
     * @return the requested advisory
     * @throws IdNotFoundException if there is no advisory with given ID
     */
    public AdvisoryResponse getAdvisory(String advisoryId) throws DatabaseException, CsafException {

        try {
            AdvisoryEntity entity = findAdvisoryEntityOrThrow(advisoryId);
            AdvisoryWrapper advisory = EntityConverter.toWrapper(entity);

            if (canViewAdvisory(advisory, getAuthentication())) {
                Authentication credentials = getAuthentication();

                AdvisoryResponse response = new AdvisoryResponse(advisoryId, advisory.getWorkflowState(),
                        advisory.getCsaf());
                response.setTitle(advisory.getDocumentTitle());
                response.setCurrentReleaseDate(advisory.getDocumentTrackingCurrentReleaseDate());
                response.setDocumentTrackingId(advisory.getDocumentTrackingId());
                response.setOwner(advisory.getOwner());
                response.setLastUpdated(entity.getUpdatedAt() == null ? null : entity.getUpdatedAt().toString());
                response.setLastUpdatedBy(entity.getUpdatedBy());
                response.setDeletable(canDeleteAdvisory(response, credentials));
                response.setChangeable(canChangeAdvisory(response, credentials));
                response.setCanCreateVersion(canCreateNewVersion(response, credentials));
                response.setAllowedStateChanges(getAllowedStates(response, credentials));
                response.setRevision(advisory.getRevision());
                return response;
            } else {
                throw new CsafException("The user has no permission to view this advisory",
                        NoPermissionForAdvisory, UNAUTHORIZED);
            }
        } catch (IOException e) {
            throw new DatabaseException(e);
        }
    }

    /**
     * The stored versions of an advisory which the user may view, newest first. A version is stored when it is
     * replaced by a newer one, so the current version is not in the list.
     *
     * @param advisoryId the ID of the advisory
     * @return the versions, without their CSAF documents
     * @throws CsafException NOT_FOUND if there is no advisory with the given ID
     */
    @Secured({CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUDITOR})
    @Transactional(readOnly = true)
    public List<AdvisoryVersionInformationResponse> getAdvisoryVersions(UUID advisoryId) throws CsafException {

        if (!postgresService.existsAdvisoryById(advisoryId)) {
            throw new CsafException("Can not find advisory with ID " + advisoryId, AdvisoryNotFound, NOT_FOUND);
        }
        Authentication credentials = getAuthentication();
        return advisoryListQueryService.findVersionsOfAdvisory(advisoryId).stream()
                .filter(version -> canViewAdvisory(version.owner(), WorkflowState.valueOf(version.workflowState()),
                        credentials, version.currentReleaseDate()))
                .map(version -> new AdvisoryVersionInformationResponse(version.versionId(), advisoryId.toString(),
                        version.trackingVersion(), version.documentTrackingId(), version.title(),
                        WorkflowState.valueOf(version.workflowState()), version.owner(),
                        version.currentReleaseDate(), version.createdAt()))
                .toList();
    }

    /**
     * One stored version of an advisory with its CSAF document. It is read-only: it has no revision and allows no
     * changes.
     *
     * @param versionId the ID of the version, see {@link #getAdvisoryVersions}
     * @return the version; its advisoryId is the ID of the advisory it belongs to
     * @throws CsafException NOT_FOUND if there is no such version, UNAUTHORIZED if the user may not view it
     */
    @Secured({CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUDITOR})
    @Transactional(readOnly = true)
    public AdvisoryResponse getAdvisoryVersion(UUID versionId) throws CsafException {

        return toViewableVersion(postgresService.findAdvisoryVersionById(versionId)
                .orElseThrow(() -> new CsafException("Can not find advisory version with ID " + versionId,
                        AdvisoryVersionNotFound, NOT_FOUND)));
    }

    private AdvisoryResponse toViewableVersion(AdvisoryVersionEntity version) throws CsafException {

        WorkflowState workflowState = WorkflowState.valueOf(version.getWorkflowState());
        JsonNode csaf = version.getCsaf();
        String releaseDate = csaf.at("/document/tracking/current_release_date").asString(null);
        if (!canViewAdvisory(version.getOwner(), workflowState, getAuthentication(), releaseDate)) {
            throw new CsafException("The user has no permission to view this advisory version",
                    NoPermissionForAdvisory, UNAUTHORIZED);
        }

        // changeable, deletable, canCreateVersion and allowedStateChanges keep their defaults: nothing is allowed
        AdvisoryResponse response = new AdvisoryResponse(version.getAdvisory().getId().toString(), workflowState, csaf);
        response.setTitle(csaf.at("/document/title").asString(null));
        response.setDocumentTrackingId(csaf.at("/document/tracking/id").asString(null));
        response.setCurrentReleaseDate(releaseDate);
        response.setOwner(version.getOwner());
        response.setCreatedAt(version.getCreatedAt().toString());
        return response;
    }

    /**
     * All differences between the CSAF documents of two versions of an advisory.
     *
     * @param advisoryId the ID of the advisory
     * @param from       the ID of a stored version, see {@link #getAdvisoryVersions}, or {@link #CURRENT_VERSION}
     * @param to         like from
     * @return the changes that lead from the one version to the other
     * @throws CsafException     NOT_FOUND if there is no such advisory, or it has no such version, UNAUTHORIZED if the
     *                           user may not view one of the versions, BAD_REQUEST if from or to is not a version
     *                           reference
     * @throws DatabaseException if the current version can not be read
     */
    @Secured({CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUDITOR})
    @Transactional(readOnly = true)
    public AdvisoryDiffResponse getAdvisoryDiff(UUID advisoryId, String from, String to)
            throws DatabaseException, CsafException {

        if (!postgresService.existsAdvisoryById(advisoryId)) {
            throw new CsafException("Can not find advisory with ID " + advisoryId, AdvisoryNotFound, NOT_FOUND);
        }
        AdvisoryResponse fromVersion = getVersionOfAdvisory(advisoryId, from);
        AdvisoryResponse toVersion = getVersionOfAdvisory(advisoryId, to);

        List<JsonNode> operations = new ArrayList<>();
        AdvisoryWrapper.calculateReadableJsonDiff(copyWithoutCommentIds(fromVersion.getCsaf()),
                copyWithoutCommentIds(toVersion.getCsaf())).forEach(operations::add);
        return new AdvisoryDiffResponse(advisoryId.toString(), toComparedVersion(from, fromVersion),
                toComparedVersion(to, toVersion), operations);
    }

    private AdvisoryResponse getVersionOfAdvisory(UUID advisoryId, String versionRef)
            throws DatabaseException, CsafException {

        if (CURRENT_VERSION.equals(versionRef)) {
            return getAdvisory(advisoryId.toString());
        }
        UUID versionId;
        try {
            versionId = UUID.fromString(versionRef);
        } catch (IllegalArgumentException ex) {
            throw new CsafException("Invalid version, expected the ID of a stored version or '" + CURRENT_VERSION + "'",
                    InvalidVersionReference, BAD_REQUEST);
        }
        return toViewableVersion(postgresService.findAdvisoryVersionById(versionId)
                .filter(version -> advisoryId.equals(version.getAdvisory().getId()))
                .orElseThrow(() -> new CsafException("Advisory " + advisoryId + " has no version with ID " + versionId,
                        AdvisoryVersionNotFound, NOT_FOUND)));
    }

    /** Only the current version contains the IDs that comments refer to, they are not part of the CSAF document. */
    private static JsonNode copyWithoutCommentIds(JsonNode csaf) {

        JsonNode copy = csaf.deepCopy();
        RemoveIdHelper.removeCommentIds(copy);
        return copy;
    }

    private static AdvisoryDiffResponse.ComparedVersion toComparedVersion(String versionRef, AdvisoryResponse version) {

        return new AdvisoryDiffResponse.ComparedVersion(versionRef,
                version.getCsaf().at("/document/tracking/version").asString(null),
                version.getCurrentReleaseDate(), version.getWorkflowState());
    }

    /**
     * Deletes an advisory with given id from the database.
     * Comments and audit trails are removed via ON DELETE CASCADE in the schema.
     *
     * @param advisoryId the ID of the advisory to delete
     * @param revision   the revision for concurrent control
     */
    @Secured({CsafRoles.ROLE_AUTHOR})
    @Transactional
    public void deleteAdvisory(String advisoryId, String revision) throws DatabaseException, IOException, CsafException {

        LOG.debug("deleteAdvisory");
        AdvisoryEntity entity = findAdvisoryEntityOrThrow(advisoryId);
        AdvisoryWrapper advisory = EntityConverter.toWrapper(entity);
        if (canDeleteAdvisory(advisory, getAuthentication())) {
            checkAdvisoryRevision(entity, revision);
            postgresService.deleteAdvisory(entity);
        } else {
            throw new AccessDeniedException("User has not the permission to delete the advisory");
        }
    }

    /**
     * @param advisoryId      the ID of the advisory to update
     * @param revision        the revision for concurrent control
     * @param changedCsafJson the updated csaf json
     * @return the new revision of the updated csaf document
     * @throws DatabaseException if there was an error updating the advisory in the DB
     */
    @Transactional
    public String updateAdvisory(String advisoryId, String revision, CreateAdvisoryRequest changedCsafJson)
            throws IOException, DatabaseException, CsafException {

        LOG.debug("updateAdvisory");
        AdvisoryEntity existingEntity = findAdvisoryEntityOrThrow(advisoryId);
        AdvisoryWrapper oldAdvisoryNode = EntityConverter.toWrapper(existingEntity);

        Authentication credentials = getAuthentication();
        if (canChangeAdvisory(oldAdvisoryNode, credentials)) {
            checkAdvisoryRevision(existingEntity, revision);

            if (changedCsafJson.getSummary() == null || changedCsafJson.getSummary().isBlank()) {
                throw new CsafException("Summary must not be empty", SummaryInHistoryEmpty, UNPROCESSABLE_CONTENT);
            }

            AdvisoryWrapper newAdvisoryNode = AdvisoryWrapper.updateFromExisting(oldAdvisoryNode, changedCsafJson);
            newAdvisoryNode.setRevision(revision);
            newAdvisoryNode.setDocumentTrackingGeneratorEngineName(buildProperties.getName());
            newAdvisoryNode.setDocumentTrackingGeneratorEngineVersion(buildProperties.getVersion());
            PatchType changeType = AdvisoryWorkflowUtil.getChangeType(oldAdvisoryNode, newAdvisoryNode,
                    configuration.getVersioning().getLevenshtein());
            String nextVersion = oldAdvisoryNode.getVersioningStrategy().getNextVersion(changeType,
                    oldAdvisoryNode.getDocumentTrackingVersion(), oldAdvisoryNode.getLastVersion());
            newAdvisoryNode.setDocumentTrackingVersion(nextVersion);
            String timestampNow = getCurrentTimestamp();
            if (newAdvisoryNode.currentReleaseDateIsNotSetOrInPast(timestampNow)) {
                newAdvisoryNode.setDocumentTrackingCurrentReleaseDate(timestampNow);
            }
            if (oldAdvisoryNode.usesSemanticVersioning()
                    && newAdvisoryNode.versionIsUntilIncludingInitialPublication()
                    && !oldAdvisoryNode.getDocumentTrackingVersion().equals(nextVersion)) {
                newAdvisoryNode.addRevisionHistoryElement(changedCsafJson, timestampNow);
            } else {
                newAdvisoryNode.editLastRevisionHistoryElement(changedCsafJson, timestampNow);
            }

            // goal: always but avoid generating for non-published documents.
            if (this.selfRefRegenerationMode == SelfRefRegenerationMode.ALWAYS
                    && oldAdvisoryNode.getLastMajorVersion() >= 1) {
                regenerateSelfReference(newAdvisoryNode);
            }

            AdvisoryEntity updated = EntityConverter.toEntity(newAdvisoryNode, existingEntity);
            AdvisoryEntity saved = postgresService.saveAdvisory(updated, credentials.getName());

            // Persist audit trail
            AdvisoryAuditTrailDiffWrapper diffWrapper =
                    AdvisoryAuditTrailDiffWrapper.createNewFromAdvisories(oldAdvisoryNode, newAdvisoryNode);
            AuditTrailDocumentEntity auditEntity = EntityConverter.toAuditTrailDocumentEntity(
                    saved,
                    credentials.getName(),
                    ChangeType.Update,
                    diffWrapper.getDiffPatch(),
                    diffWrapper.getOldDocVersion(),
                    diffWrapper.getDocVersion()
            );
            postgresService.saveAuditTrailDocument(auditEntity);

            return String.valueOf(saved.getVersion());
        } else {
            throw new CsafException("User has no permission to edit the advisory", NoPermissionForAdvisory, UNAUTHORIZED);
        }
    }

    private boolean isCreateHtmlReference() {
        return this.configuration.getWorkflow() != null && this.configuration.getWorkflow().isCreateHtmlReference();
    }

    private void regenerateSelfReference(AdvisoryWrapper advisoryNode) {
        advisoryNode.generateOrUpdateSelfReference(this.referencesBaseUrl, isCreateHtmlReference());
    }

    private AdvisoryWrapper finalizePublication(AdvisoryWrapper advisoryNode, String proposedTime) throws CsafException, IOException {
        AdvisoryWrapper releaseReadyNode = createReleaseReadyAdvisoryAndValidate(advisoryNode, proposedTime);
        setFinalTrackingId(releaseReadyNode);
        if (this.selfRefRegenerationMode == SelfRefRegenerationMode.ALWAYS
                || (this.selfRefRegenerationMode == SelfRefRegenerationMode.INITIAL && releaseReadyNode.getLastMajorVersion() < 1)) {
            regenerateSelfReference(releaseReadyNode);
        }
        return releaseReadyNode;
    }

    /**
     * Manually assign the final tracking id for an advisory, if none has been assigned yet.
     *
     * @param advisoryId the ID of the advisory to assign the tracking id for
     * @param revision   the revision for concurrent control
     * @return the new revision of the updated csaf document
     * @throws IOException       if there was an error reading the advisory from the DB
     * @throws DatabaseException if the advisory with the given id does not exist
     * @throws CsafException     if the user has no permission to edit the advisory or if the advisory already has a final tracking id assigned
     */
    @Transactional
    public String assignTrackingId(String advisoryId, String revision) throws IOException, DatabaseException, CsafException {

        LOG.debug("assignTrackingId");
        AdvisoryEntity existingEntity = findAdvisoryEntityOrThrow(advisoryId);
        AdvisoryWrapper existingAdvisoryNode = EntityConverter.toWrapper(existingEntity);
        Authentication credentials = getAuthentication();
        if (!canChangeAdvisory(existingAdvisoryNode, credentials)) {
            throw new CsafException("User has no permission to edit the advisory", NoPermissionForAdvisory, UNAUTHORIZED);
        }

        if (existingAdvisoryNode.isFinalTrackingIdAssigned()) {
            throw new CsafException("Advisory already has a final tracking id assigned",
                    TrackingIdAlreadyAssigned, CONFLICT);
        }

        checkAdvisoryRevision(existingEntity, revision);

        AdvisoryWrapper oldAdvisoryNode = AdvisoryWrapper.createCopy(existingAdvisoryNode);
        setFinalTrackingId(existingAdvisoryNode);
        existingAdvisoryNode.setRevision(revision);

        AdvisoryEntity updated = EntityConverter.toEntity(existingAdvisoryNode, existingEntity);
        AdvisoryEntity saved = postgresService.saveAdvisory(updated, credentials.getName());

        AdvisoryAuditTrailDiffWrapper diffWrapper =
                AdvisoryAuditTrailDiffWrapper.createNewFromAdvisories(oldAdvisoryNode, existingAdvisoryNode);
        AuditTrailDocumentEntity auditEntity = EntityConverter.toAuditTrailDocumentEntity(
                saved,
                credentials.getName(),
                ChangeType.Update,
                diffWrapper.getDiffPatch(),
                diffWrapper.getOldDocVersion(),
                diffWrapper.getDocVersion()
        );
        postgresService.saveAuditTrailDocument(auditEntity);

        return String.valueOf(saved.getVersion());
    }

    /**
     * Export the Advisory with the given advisoryId in the given format.
     *
     * @param advisoryId the id of the advisory that should be exported
     * @param format     the format in which the export should be written (default JSON on null)
     * @return the path to the temporary file that contains the export
     */
    @Secured({CsafRoles.ROLE_REGISTERED, CsafRoles.ROLE_AUDITOR})
    public Path exportAdvisory(
            @Nonnull final String advisoryId,
            @Nullable final ExportFormat format)
            throws IOException, CsafException {

        try {
            AdvisoryEntity entity = findAdvisoryEntityOrThrow(advisoryId);
            AdvisoryWrapper advisoryNode = EntityConverter.toWrapper(entity);
            final JsonNode csaf = advisoryNode.getCsaf();
            RemoveIdHelper.removeCommentIds(csaf);
            final String csafDocument = csaf.toString();

            final String filename = advisoryNode.getDocumentTrackingId() == null ? "advisory__" : advisoryNode.getDocumentTrackingId();

            // if format is JSON - write it to temporary file and return the path
            if (format == ExportFormat.JSON || format == null) {
                final Path jsonFile = Files.createTempFile(filename, ".json");
                Files.writeString(jsonFile, csafDocument);
                return jsonFile;
            } else {
                final String htmlExport = javascriptExporter.createHtml(csafDocument);
                final Path htmlFile = Files.createTempFile(filename, ".html");
                Files.writeString(htmlFile, htmlExport);
                if (format == ExportFormat.HTML) {
                    return htmlFile;
                } else if (format == ExportFormat.Markdown && pandocService.isReady()) {
                    final Path markdownFile = Files.createTempFile(filename, ".md");
                    pandocService.convert(htmlFile, markdownFile);
                    Files.delete(htmlFile);
                    return markdownFile;
                } else if (format == ExportFormat.PDF && weasyprintService.isReady()) {
                    final Path pdfFile = Files.createTempFile(filename, ".pdf");
                    weasyprintService.convert(htmlFile, pdfFile);
                    Files.delete(htmlFile);
                    return pdfFile;
                }
                throw new CsafException("Unknown export format: " + format,
                        CsafExceptionKey.UnknownExportFormat, BAD_REQUEST);
            }
        } catch (IdNotFoundException e) {
            throw new CsafException("Can not find advisory with ID " + advisoryId,
                    CsafExceptionKey.AdvisoryNotFound, NOT_FOUND);
        } catch (DatabaseException e) {
            throw new CsafException("Database error reading advisory " + advisoryId,
                    CsafExceptionKey.AdvisoryNotFound, NOT_FOUND);
        }
    }


    /**
     * Changes the workflow state of the advisory to the given new WorkflowState.
     *
     * @param advisoryId              the ID of the advisory to update the workflow state of
     * @param revision                the revision for concurrent control
     * @param newWorkflowState        the new workflow state to set
     * @param proposedTime            optional proposed publication time
     * @param documentTrackingStatus  optional new document tracking status
     * @return the new revision of the updated csaf document
     */
    @Transactional
    public String changeAdvisoryWorkflowState(String advisoryId, String revision,
                                              WorkflowState newWorkflowState, String proposedTime,
                                              DocumentTrackingStatus documentTrackingStatus)
            throws IOException, DatabaseException, CsafException {

        Authentication credentials = getAuthentication();
        AdvisoryEntity existingEntity = findAdvisoryEntityOrThrow(advisoryId);
        AdvisoryWrapper existingAdvisoryNode = EntityConverter.toWrapper(existingEntity);

        final var allowOwnDocumentsApproved = configuration.getWorkflow().isAllowOwnDocumentsApproved();
        if (canChangeWorkflow(existingAdvisoryNode, newWorkflowState, credentials, allowOwnDocumentsApproved)) {
            checkAdvisoryRevision(existingEntity, revision);

            WorkflowState previousWorkflowState = existingAdvisoryNode.getWorkflowState();
            String previousVersion = existingAdvisoryNode.getDocumentTrackingVersion();
            String workflowStateChangeMsg = "Status changed from " + previousWorkflowState
                    + " to " + newWorkflowState;

            existingAdvisoryNode.setWorkflowState(newWorkflowState);
            if (documentTrackingStatus != null) {
                existingAdvisoryNode.setDocumentTrackingStatus(documentTrackingStatus);
            }

            if (newWorkflowState == WorkflowState.Approved) {
                String nextVersion = existingAdvisoryNode.getVersioningStrategy()
                        .getNextApprovedVersion(existingAdvisoryNode.getDocumentTrackingVersion());
                existingAdvisoryNode.setDocumentTrackingVersion(nextVersion);
                String timestampNow = getCurrentTimestamp();
                if (existingAdvisoryNode.currentReleaseDateIsNotSetOrInPast(timestampNow)) {
                    existingAdvisoryNode.setDocumentTrackingCurrentReleaseDate(timestampNow);
                }
                if (existingAdvisoryNode.usesSemanticVersioning()
                        && existingAdvisoryNode.versionIsUntilIncludingInitialPublication()) {
                    existingAdvisoryNode.addRevisionHistoryElement(workflowStateChangeMsg, "", timestampNow);
                } else if (existingAdvisoryNode.usesIntegerVersioning() && "0".equals(previousVersion)) {
                    String lastRevSummary = existingAdvisoryNode.getLastRevisionHistoryElementSummary();
                    existingAdvisoryNode.addRevisionHistoryElement(lastRevSummary, "", timestampNow);
                } else {
                    existingAdvisoryNode.setLastRevisionHistoryElementNumberAndDate(nextVersion, timestampNow);
                }
            }

            if (newWorkflowState == WorkflowState.Draft) {
                String nextVersion = existingAdvisoryNode.getVersioningStrategy()
                        .getNextDraftVersion(existingAdvisoryNode.getDocumentTrackingVersion());
                existingAdvisoryNode.setDocumentTrackingVersion(nextVersion);
                String timestampNow = getCurrentTimestamp();
                if (existingAdvisoryNode.currentReleaseDateIsNotSetOrInPast(timestampNow)) {
                    existingAdvisoryNode.setDocumentTrackingCurrentReleaseDate(timestampNow);
                }
                if (existingAdvisoryNode.usesSemanticVersioning()
                        && existingAdvisoryNode.versionIsUntilIncludingInitialPublication()) {
                    existingAdvisoryNode.addRevisionHistoryElement(workflowStateChangeMsg, "", timestampNow);
                } else {
                    existingAdvisoryNode.setLastRevisionHistoryElementNumberAndDate(nextVersion, timestampNow);
                }
            }

            if (newWorkflowState == WorkflowState.Review
                    && this.trackingIdAssignmentPhase == TrackingIdAssignmentPhase.REVIEW) {
                setFinalTrackingId(existingAdvisoryNode);
            }

            if (newWorkflowState == WorkflowState.RfPublication) {
                createReleaseReadyAdvisoryAndValidate(existingAdvisoryNode, proposedTime);
            }

            if (newWorkflowState == WorkflowState.AutoPublish) {
                if (proposedTime == null) {
                    proposedTime = existingAdvisoryNode.getDocumentTrackingCurrentReleaseDate();
                    if (proposedTime == null) {
                        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'.000000000Z");
                        proposedTime = sdf.format(new Date());
                    }
                }

                if (documentTrackingStatus == null) {
                    existingAdvisoryNode.setDocumentTrackingStatus(DocumentTrackingStatus.Final);
                }

                if (existingAdvisoryNode.getDocumentDistributionTlp() == null) {
                    throw new CsafException("TLP-Level missing", CsafExceptionKey.AdvisoryValidationError, BAD_REQUEST);
                }
                //TODO: Check, if further checks for upload are needed
                
                existingAdvisoryNode = finalizePublication(existingAdvisoryNode, proposedTime);
            }

            if (newWorkflowState == WorkflowState.Published && (previousWorkflowState != WorkflowState.AutoPublish)) {

                existingAdvisoryNode = finalizePublication(existingAdvisoryNode, proposedTime);
            }

            // Persist workflow audit trail
            AuditTrailWorkflowEntity workflowAudit = EntityConverter.toAuditTrailWorkflowEntity(
                    existingEntity,
                    credentials.getName(),
                    previousWorkflowState.name(),
                    newWorkflowState.name(),
                    previousVersion,
                    existingAdvisoryNode.getDocumentTrackingVersion()
            );
            postgresService.saveAuditTrailWorkflow(workflowAudit);

            existingAdvisoryNode.setRevision(revision);
            AdvisoryEntity updated = EntityConverter.toEntity(existingAdvisoryNode, existingEntity);
            AdvisoryEntity saved = postgresService.saveAdvisory(updated, credentials.getName());
            return String.valueOf(saved.getVersion());
        } else {
            throw new CsafException(
                    "User has not the permission to change the workflow state of the advisory",
                    NoPermissionForAdvisory, UNAUTHORIZED);
        }
    }

    /**
     * Set the final tracking id in the advisory, unless a final tracking id is already assigned.
     *
     * @param advisoryNode the node to set the tracking id
     * @throws CsafException error creating counter
     */
    void setFinalTrackingId(AdvisoryWrapper advisoryNode) throws CsafException {

        if (advisoryNode.isFinalTrackingIdAssigned()) {
            return;
        }

        final long sequentialNumber = getNewTrackingIdCounter(TrackingIdCounter.FINAL_OBJECT_ID);
        advisoryNode.setFinalTrackingId(this.trackingidCompany, this.trackingidDigits, sequentialNumber);
    }

    private AdvisoryWrapper createReleaseReadyAdvisoryAndValidate(AdvisoryWrapper advisory,
                                                                  String releaseDate) throws CsafException, IOException {

        AdvisoryWrapper advisoryCopy = AdvisoryWrapper.createCopy(advisory);

        String versionWithoutSuffix = advisoryCopy.getVersioningStrategy()
                .removeVersionSuffix(advisoryCopy.getDocumentTrackingVersion());
        advisoryCopy.setDocumentTrackingVersion(versionWithoutSuffix);

        String currentReleaseDate = advisoryCopy.getDocumentTrackingCurrentReleaseDate();
        String timestampNow = getCurrentTimestamp();
        if (releaseDate == null) {
            if (currentReleaseDate != null && timestampIsBefore(timestampNow, currentReleaseDate)) {
                releaseDate = currentReleaseDate;
            } else {
                releaseDate = timestampNow;
            }
        } else if (currentReleaseDate != null && timestampIsBefore(releaseDate, currentReleaseDate)) {
            releaseDate = currentReleaseDate;
        }

        advisoryCopy.setDocumentTrackingCurrentReleaseDate(releaseDate);

        String summary = configuration.getSummary().getPublication();
        if (advisory.versionIsAfterInitialPublication()) {
            summary = advisory.getLastRevisionHistoryElementSummary();
        }
        advisoryCopy.removeAllPrereleaseVersions();
        if (advisoryCopy.usesSemanticVersioning()) {
            advisoryCopy.addRevisionHistoryElement(summary, "", releaseDate);
        } else {
            advisoryCopy.editLastRevisionHistoryElement(summary, "", releaseDate);
        }

        if (advisoryCopy.getLastMajorVersion() == 0) {
            advisoryCopy.setDocumentTrackingInitialReleaseDate(releaseDate);
        }

        if (!ValidatorServiceClient.isAdvisoryValid(this.validationBaseUrl, advisoryCopy)) {
            throw new CsafException("Advisory is no valid CSAF document",
                    CsafExceptionKey.AdvisoryValidationError, HttpStatus.UNPROCESSABLE_CONTENT);
        }

        return advisoryCopy;
    }

    /**
     * Adds a new version of the document in Draft workflow state.
     *
     * @param advisoryId the ID of the advisory to create a new version of
     * @param revision   the revision for concurrent control
     * @return the revision of the updated CSAF document
     */
    @Transactional
    public String createNewCsafDocumentVersion(String advisoryId, String revision)
            throws IOException, DatabaseException, CsafException {

        LOG.debug("createNewCsafDocumentVersion");
        Authentication credentials = getAuthentication();
        AdvisoryEntity existingEntity = findAdvisoryEntityOrThrow(advisoryId);
        AdvisoryWrapper existingAdvisoryNode = EntityConverter.toWrapper(existingEntity);

        if (canCreateNewVersion(existingAdvisoryNode, credentials)) {
            checkAdvisoryRevision(existingEntity, revision);

            // Persist a version snapshot of the current Published state
            AdvisoryWrapper advisoryVersionBackup = AdvisoryWrapper.createVersionFrom(existingAdvisoryNode);
            AdvisoryVersionEntity versionEntity =
                    EntityConverter.toVersionEntity(advisoryVersionBackup, existingEntity);
            postgresService.saveAdvisoryVersion(versionEntity);

            // Capture pre-mutation state for the audit trail before any mutations occur
            String previousWorkflowState = existingAdvisoryNode.getWorkflowState().name();
            String previousDocVersion = existingAdvisoryNode.getDocumentTrackingVersion();

            // Update the advisory to Draft for new version editing
            existingAdvisoryNode.setLastVersion(existingAdvisoryNode.getDocumentTrackingVersion());
            existingAdvisoryNode.setWorkflowState(WorkflowState.Draft);
            existingAdvisoryNode.setDocumentTrackingStatus(DocumentTrackingStatus.Draft);
            existingAdvisoryNode.setDocumentTrackingVersion(existingAdvisoryNode.getVersioningStrategy()
                    .getNewDocumentVersion(existingAdvisoryNode.getDocumentTrackingVersion()));
            String timestampNow = getCurrentTimestamp();
            existingAdvisoryNode.setDocumentTrackingCurrentReleaseDate(timestampNow);
            existingAdvisoryNode.addRevisionHistoryElement("New Version", "", timestampNow);
            existingAdvisoryNode.setRevision(revision);

            // Persist workflow audit trail using pre-mutation values
            AuditTrailWorkflowEntity workflowAudit = EntityConverter.toAuditTrailWorkflowEntity(
                    existingEntity,
                    credentials.getName(),
                    previousWorkflowState,
                    WorkflowState.Draft.name(),
                    previousDocVersion,
                    existingAdvisoryNode.getDocumentTrackingVersion()
            );
            postgresService.saveAuditTrailWorkflow(workflowAudit);

            // Delete existing comments (new version starts clean)
            postgresService.deleteCommentsByAdvisoryId(UUID.fromString(advisoryId));

            AdvisoryEntity updated = EntityConverter.toEntity(existingAdvisoryNode, existingEntity);
            AdvisoryEntity saved = postgresService.saveAdvisory(updated, credentials.getName());
            return String.valueOf(saved.getVersion());
        } else {
            throw new CsafException("User has not the permission to create a new Version in this state",
                    NoPermissionForAdvisory, UNAUTHORIZED);
        }
    }

    /**
     * Adds a comment to the advisory.
     *
     * @param advisoryId the ID of the advisory to add the comment to
     * @param comment    the comment to add as JSON string, requires a commentText
     * @return a tuple of ID and revision of the added comment
     */
    @Secured({CsafRoles.ROLE_AUTHOR, CsafRoles.ROLE_REVIEWER})
    @Transactional
    public IdAndRevision addComment(String advisoryId, CreateCommentRequest comment)
            throws DatabaseException, CsafException {

        LOG.debug("addComment");
        Authentication credentials = getAuthentication();
        AdvisoryInformationResponse advisoryInfo = getAdvisoryInfoForId(advisoryId);

        if (AdvisoryWorkflowUtil.canAddAndReplyCommentToAdvisory(advisoryInfo, credentials)) {

            CommentWrapper newComment = CommentWrapper.createNew(advisoryId, comment);
            newComment.setOwner(credentials.getName());

            AdvisoryEntity advisoryEntity;
            try {
                advisoryEntity = findAdvisoryEntityOrThrow(advisoryId);
            } catch (IOException e) {
                throw new DatabaseException(e);
            }
            CommentEntity commentEntity = EntityConverter.toEntity(newComment, advisoryEntity, null);
            CommentEntity savedComment = postgresService.saveComment(commentEntity);

            AuditTrailCommentEntity auditEntity = EntityConverter.toAuditTrailCommentEntity(
                    savedComment, credentials.getName(), ChangeType.Create, newComment.getText());
            postgresService.saveAuditTrailComment(auditEntity);

            return new IdAndRevision(savedComment.getId().toString(), String.valueOf(savedComment.getVersion()));
        } else {
            throw new AccessDeniedException("User has not the permission to add a comment to the advisory");
        }
    }

    /**
     * Get a specific comment (or answer).
     *
     * @param commentId the ID of the comment to get
     * @return the requested comment
     */
    @Secured({CsafRoles.ROLE_AUTHOR, CsafRoles.ROLE_REVIEWER, CsafRoles.ROLE_AUDITOR})
    public CommentResponse getComment(String commentId) throws DatabaseException, CsafException {

        CommentEntity commentEntity = findCommentEntityOrThrow(commentId);
        Authentication credentials = getAuthentication();
        String advisoryId = commentEntity.getAdvisory().getId().toString();
        AdvisoryInformationResponse advisoryInfo = getAdvisoryInfoForId(advisoryId);

        if (AdvisoryWorkflowUtil.canViewComment(advisoryInfo, credentials)) {
            String answerTo = (commentEntity.getAnswerTo() != null)
                    ? commentEntity.getAnswerTo().getId().toString() : null;
            return new CommentResponse(
                    commentId,
                    String.valueOf(commentEntity.getVersion()),
                    advisoryId,
                    commentEntity.getOwner(),
                    commentEntity.getCommentText(),
                    commentEntity.getCsafNodeId(),
                    commentEntity.getFieldName(),
                    answerTo
            );
        } else {
            throw new CsafException("User has not the permission to view comment from the advisory",
                    NoPermissionForAdvisory, UNAUTHORIZED);
        }
    }

    /**
     * Retrieves all comments for a given advisory.
     *
     * @param advisoryId the ID of the advisory to get comments of
     * @return a list of information on all comments for the requested advisory
     */
    @Secured({CsafRoles.ROLE_AUTHOR, CsafRoles.ROLE_REVIEWER, CsafRoles.ROLE_AUDITOR})
    public List<CommentInformationResponse> getComments(String advisoryId) throws CsafException {

        Authentication credentials = getAuthentication();
        AdvisoryInformationResponse advisoryInfo = getAdvisoryInfoForId(advisoryId);

        if (AdvisoryWorkflowUtil.canViewComment(advisoryInfo, credentials)) {
            return postgresService.findCommentsByAdvisoryId(UUID.fromString(advisoryId)).stream()
                    .map(EntityConverter::toCommentInfo)
                    .toList();
        } else {
            throw new AccessDeniedException("User has not the permission to add a comment to the advisory");
        }
    }

    /**
     * Deletes a comment without its answers from the database.
     *
     * @param commentId       the ID of the comment to remove
     * @param commentRevision the comment's revision for concurrent control
     */
    @Transactional
    void deleteComment(String commentId, String commentRevision) throws DatabaseException, CsafException {

        CommentEntity entity = findCommentEntityOrThrow(commentId);
        checkCommentRevision(entity, commentRevision);
        // Audit trail entries are removed via ON DELETE CASCADE in the schema
        postgresService.deleteComment(entity);
    }

    /**
     * Updates the text of a comment (or answer).
     *
     * @param commentId the ID of the comment to update
     * @param revision  the revision for concurrent control
     * @param newText   the updated text of the comment
     * @return the new revision of the updated comment
     */
    @Secured({CsafRoles.ROLE_AUTHOR, CsafRoles.ROLE_REVIEWER})
    @Transactional
    public String updateComment(String advisoryId, String commentId, String revision, String newText)
            throws IOException, DatabaseException, CsafException {

        Authentication credentials = getAuthentication();
        CommentEntity commentEntity = findCommentEntityOrThrow(commentId);
        final String commentOwner = commentEntity.getOwner();
        if (commentOwner == null || !commentOwner.equals(credentials.getName())) {
            throw new AccessDeniedException("User has not the permission to change the comment");
        }
        checkCommentRevision(commentEntity, revision);
        commentEntity.setCommentText(newText);
        CommentEntity saved = postgresService.saveComment(commentEntity);

        AuditTrailCommentEntity auditEntity = EntityConverter.toAuditTrailCommentEntity(
                saved, credentials.getName(), ChangeType.Update, newText);
        postgresService.saveAuditTrailComment(auditEntity);

        return String.valueOf(saved.getVersion());
    }

    /**
     * Adds an answer to a comment.
     *
     * @param commentId   the ID of the comment to add the answer to
     * @param commentText the answer to add, requires a commentText
     * @return a tuple of ID and revision of the added comment
     */
    @Secured({CsafRoles.ROLE_AUTHOR, CsafRoles.ROLE_REVIEWER})
    @Transactional
    public IdAndRevision addAnswer(String advisoryId, String commentId, String commentText)
            throws DatabaseException, CsafException {

        Authentication credentials = getAuthentication();
        AdvisoryInformationResponse advisoryInfo = getAdvisoryInfoForId(advisoryId);

        if (AdvisoryWorkflowUtil.canAddAndReplyCommentToAdvisory(advisoryInfo, credentials)) {

            AdvisoryEntity advisoryEntity;
            try {
                advisoryEntity = findAdvisoryEntityOrThrow(advisoryId);
            } catch (IOException e) {
                throw new DatabaseException(e);
            }
            CommentEntity parentComment = findCommentEntityOrThrow(commentId);

            CommentWrapper newAnswer = CommentWrapper.createNewAnswerFromJson(advisoryId, commentId, commentText);
            newAnswer.setOwner(credentials.getName());

            CommentEntity answerEntity = EntityConverter.toEntity(newAnswer, advisoryEntity, null);
            answerEntity.setAnswerTo(parentComment);
            CommentEntity savedAnswer = postgresService.saveComment(answerEntity);

            AuditTrailCommentEntity auditEntity = EntityConverter.toAuditTrailCommentEntity(
                    savedAnswer, credentials.getName(), ChangeType.Create, commentText);
            postgresService.saveAuditTrailComment(auditEntity);

            return new IdAndRevision(savedAnswer.getId().toString(), String.valueOf(savedAnswer.getVersion()));
        } else {
            throw new AccessDeniedException("User has not the permission to add a comment to the advisory");
        }
    }

    /**
     * Retrieves all answers for a given comment.
     *
     * @param commentId the ID of the comment to get answers of
     * @return a list of information on all answers for the requested comment
     */
    @Secured({CsafRoles.ROLE_AUTHOR, CsafRoles.ROLE_REVIEWER, CsafRoles.ROLE_AUDITOR})
    public List<AnswerInformationResponse> getAnswers(String advisoryId, String commentId)
            throws CsafException {

        Authentication credentials = getAuthentication();
        AdvisoryInformationResponse advisoryInfo = getAdvisoryInfoForId(advisoryId);

        if (AdvisoryWorkflowUtil.canViewComment(advisoryInfo, credentials)) {
            return postgresService.findAnswersByCommentId(UUID.fromString(commentId)).stream()
                    .map(EntityConverter::toAnswerInfo)
                    .toList();
        } else {
            throw new AccessDeniedException("User has not the permission to view comments of the advisory");
        }
    }

    /**
     * Deletes an answer from the database.
     *
     * @param answerId       the ID of the comment to remove
     * @param answerRevision the comment's revision for concurrent control
     */
    @Transactional
    void deleteAnswer(String answerId, String answerRevision) throws DatabaseException, CsafException {

        CommentEntity entity = findCommentEntityOrThrow(answerId);
        checkCommentRevision(entity, answerRevision);
        // Audit trail entries are removed via ON DELETE CASCADE
        postgresService.deleteComment(UUID.fromString(answerId));
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    /**
     * Load an advisory info response for the given ID without requiring a full wrapper load.
     * Used for permission checks before comment operations.
     */
    private AdvisoryInformationResponse getAdvisoryInfoForId(String advisoryId) throws CsafException {

        Optional<AdvisoryEntity> optionalEntity = postgresService.findAdvisoryById(UUID.fromString(advisoryId));
        if (optionalEntity.isEmpty()) {
            throw new CsafException("Advisory not found", CsafExceptionKey.AdvisoryNotFound, NOT_FOUND);
        }
        return EntityConverter.toAdvisoryInfo(optionalEntity.get());
    }

    /**
     * Load an advisory entity by ID, throwing a DatabaseException when not found.
     */
    private AdvisoryEntity findAdvisoryEntityOrThrow(String advisoryId)
            throws IOException, DatabaseException {

        try {
            UUID id = UUID.fromString(advisoryId);
            return postgresService.findAdvisoryById(id)
                    .orElseThrow(() -> new IdNotFoundException("Advisory not found: " + advisoryId));
        } catch (IllegalArgumentException e) {
            throw new IdNotFoundException("Invalid advisory ID format: " + advisoryId);
        }
    }

    /**
     * Load a comment entity by ID, throwing a DatabaseException when not found.
     */
    private CommentEntity findCommentEntityOrThrow(String commentId) throws DatabaseException {

        try {
            UUID id = UUID.fromString(commentId);
            return postgresService.findCommentById(id)
                    .orElseThrow(() -> new IdNotFoundException("Comment not found: " + commentId));
        } catch (IllegalArgumentException e) {
            throw new IdNotFoundException("Invalid comment ID format: " + commentId);
        }
    }

    /**
     * Verify that the client-supplied revision still matches the advisory's current
     * optimistic-lock version before allowing a mutation to proceed.
     *
     * @param entity   the freshly loaded advisory entity
     * @param revision the revision the client last saw
     * @throws CsafException with {@link CsafExceptionKey#CsafHasWrongRevision} (HTTP 409) if the
     *                        advisory was changed by someone else in the meantime
     */
    private void checkAdvisoryRevision(AdvisoryEntity entity, String revision) throws CsafException {
        if (!String.valueOf(entity.getVersion()).equals(revision)) {
            throw new CsafException(
                    "The advisory was changed by someone else in the meantime, please reload and try again",
                    CsafHasWrongRevision, CONFLICT);
        }
    }

    /**
     * Verify that the client-supplied revision still matches the comment's current
     * optimistic-lock version before allowing a mutation to proceed.
     *
     * @param entity   the freshly loaded comment entity
     * @param revision the revision the client last saw
     * @throws CsafException with {@link CsafExceptionKey#CsafHasWrongRevision} (HTTP 409) if the
     *                        comment was changed by someone else in the meantime
     */
    private void checkCommentRevision(CommentEntity entity, String revision) throws CsafException {
        if (!String.valueOf(entity.getVersion()).equals(revision)) {
            throw new CsafException(
                    "The comment was changed by someone else in the meantime, please reload and try again",
                    CsafHasWrongRevision, CONFLICT);
        }
    }

    private Authentication getAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private String getCurrentTimestamp() {
        return DateTimeFormatter.ISO_INSTANT.format(Instant.now());
    }
}
