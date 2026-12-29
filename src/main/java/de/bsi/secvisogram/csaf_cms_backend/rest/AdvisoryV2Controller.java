package de.bsi.secvisogram.csaf_cms_backend.rest;

import de.bsi.secvisogram.csaf_cms_backend.SecvisogramApplication;
import de.bsi.secvisogram.csaf_cms_backend.db.DatabaseException;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.rest.error.ApiError;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryDiffResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryPageResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryVersionInformationResponse;
import de.bsi.secvisogram.csaf_cms_backend.service.AdvisoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Version 2 of the advisory list: paged, sorted, and filtered only on fields stored as columns. Also reads and
 * compares the stored versions of an advisory.
 */
@RestController
@RequestMapping(SecvisogramApplication.BASE_ROUTE_V2 + "advisories")
@Tag(name = "Advisory", description = "API for Creating, Retrieving, Updating and Deleting of CSAF documents,"
        + " including their Versions, Comments and Workflow States.")
public class AdvisoryV2Controller {

    private static final Logger LOG = LoggerFactory.getLogger(AdvisoryV2Controller.class);

    @Autowired
    private AdvisoryService advisoryService;

    /**
     * One page of the advisories the user may see.
     *
     * @param expression optional filter expression as JSON
     * @param page       zero-based page number
     * @param size       entries per page
     * @param sort       sort criteria
     * @return the page and the total number of matching advisories
     */
    @GetMapping("")
    @Operation(
            summary = "Get one page of the authorized advisories.",
            tags = {"Advisory"},
            description = "Like GET /api/v1/advisories, but paged and sorted, and filter and sort accept only fields"
                    + " stored as columns. Version snapshots are not listed, also not for auditors."
    )
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "The page of advisories.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = AdvisoryPageResponse.class))),
        @ApiResponse(responseCode = "400", description = "Invalid filter expression, sort or page parameter.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "Unauthorized access."),
        @ApiResponse(responseCode = "403", description = "The user has none of the roles that may list advisories.")
    })
    // sort is read from the request itself (see below), so it is documented here instead of on a method parameter
    @Parameter(name = "sort", in = ParameterIn.QUERY,
            array = @ArraySchema(schema = @Schema(type = "string", example = "title,asc")),
            description = """
                    Sort criteria, repeatable: `field`, `field,asc` or `field,desc`. Default: `lastUpdated,desc`.

                    **Fields**
                    - Workflow: `workflowState`, `owner`, `lastUpdated`, `lastUpdatedBy`, `createdAt`
                    - Document: `trackingId`, `title`, `currentReleaseDate`, `initialReleaseDate`,
                      `trackingVersion` (text order), `trackingStatus`, `category`, `csafVersion`, `tlp`,
                      `publisherName`, `revisionHistoryLength`
                    - CVSS: `cvssV2Score`, `cvssV3Score`, `cvssV4Score`,
                      `critical` (the highest CVSS v4 score, else v3, else v2)

                    **Notes**
                    - The CVSS fields are the highest base score over all vulnerabilities.
                    - Empty values sort last. Blank values are ignored.
                    - Text fields sort by the collation of the database (e.g. under C or POSIX upper case comes
                      before lower case).""")
    public ResponseEntity<?> listAdvisoryPage(
            @RequestParam(required = false)
            @Parameter(in = ParameterIn.QUERY, name = "expression",
                    description = """
                            The filter expression in JSON format, as for GET /api/v1/advisories, but only on the
                            selectors below.

                            Example: `{ "type" : "Operator", "selector" : [ "csaf", "product_tree", "serial_number" ],
                            "value" : "12345", "valueType" : "Text", "operatorType" : "Equal" }`

                            **Text selectors** (valueType `Text`)
                            - Workflow: `["owner"]`, `["workflowState"]`, `["lastUpdated"]`, `["lastUpdatedBy"]`,
                              `["createdAt"]`
                            - Document: `["csaf","document","tracking","id"]`, `["csaf","document","title"]`,
                              `["csaf","document","tracking","current_release_date"]`,
                              `["csaf","document","tracking","initial_release_date"]`,
                              `["csaf","document","tracking","version"]`, `["csaf","document","tracking","status"]`,
                              `["csaf","document","tracking","aliases"]`, `["csaf","document","category"]`,
                              `["csaf","document","csaf_version"]`, `["csaf","document","distribution","tlp","label"]`,
                              `["csaf","document","publisher","name"]`,
                              `["csaf","document","publisher","category"]`,
                              `["csaf","document","publisher","namespace"]`
                            - Revision history: `["csaf","document","tracking","revision_history","date"]`,
                              `["csaf","document","tracking","revision_history","number"]`,
                              `["csaf","document","tracking","revision_history","summary"]`
                            - Vulnerabilities: `["csaf","vulnerabilities","cve"]`,
                              `["csaf","vulnerabilities","ids","text"]`
                            - Product tree: `["csaf","product_tree", X]`, where X is one of the names below.
                              The selector is a flat name, not a path into the tree. It looks at the properties of
                              the product_tree at any depth of the recursive branches and in branches[].product,
                              full_product_names[] and product_paths[] (CSAF 2.0: relationships[]).
                              - `product_id`
                              - `product_name` (the name of a product, not of a branch)
                              - `cpe`
                              - `purl` (purls[] in CSAF 2.1, purl in 2.0)
                              - `serial_number`, `model_number`, `sku`, `sbom_url`
                              - `hash_filename`, `hash_value` (the hash algorithm is not searchable)
                              - `group_id` (of product_groups[])
                              - `branch_name` (the names of all branches, whatever the category)
                              - `vendor`, `branch_product_name`, `branch_product_version` (the names of the branches
                                of the category vendor, product_name or product_version)
                              - `x_generic_uris` and `x_extensions` are not searchable.

                            **Number selectors** (valueType `Decimal`, no ContainsIgnoreCase)
                            - `["cvssV2Score"]`, `["cvssV3Score"]`, `["cvssV4Score"]`: the highest base score over all
                              vulnerabilities, from CSAF 2.0 scores or CSAF 2.1 metrics
                            - `["critical"]`: cvssV4Score, else cvssV3Score, else cvssV2Score
                            - `["revisionHistoryLength"]`

                            **Notes**
                            - Each condition is evaluated on its own: product_id = A AND product_name = B also
                              matches an advisory in which A and B are different products.
                            - Equal uses an index, the other operators do not.
                            - Date-times (lastUpdated, createdAt, current_release_date, initial_release_date,
                              revision_history date) are ISO-8601 with offset and compared as instants.
                            - On the array fields (aliases, cve, ids text, the revision_history fields and the
                              product_tree fields) an advisory matches if any element matches.
                            - The revision_history fields are evaluated independently: date, number and summary
                              conditions can match different revisions of the same advisory.
                            - An advisory without a value for a number selector never matches.""",
                    schema = @Schema(type = "string", format = "json"))
            String expression,
            @RequestParam(defaultValue = "0")
            @Parameter(description = "Zero-based page number.")
            int page,
            @RequestParam(defaultValue = "50")
            @Parameter(description = "Entries per page, at least 1, or -1 for all entries at once (page must then be "
                    + "0).")
            int size,
            @Parameter(hidden = true)
            HttpServletRequest request
    ) {
        LOG.debug("listAdvisoryPage");
        // the raw values: binding to a list would split a single "title,asc" at the comma
        String[] sortValues = request.getParameterValues("sort");
        List<String> sort = sortValues == null ? List.of()
                : Arrays.stream(sortValues).filter(value -> !value.isBlank()).toList();
        try {
            return ResponseEntity.ok(advisoryService.getAdvisoryPage(expression, page, size, sort));
        } catch (CsafException ex) {
            return ResponseEntity.status(ex.getRecommendedHttpState()).body(new ApiError(ex.getMessage()));
        }
    }

    /**
     * The stored versions of one advisory.
     *
     * @param advisoryId the ID of the advisory
     * @return the versions the user may view, newest first
     */
    @GetMapping("/{advisoryId}/advisoryVersions")
    @Operation(
            summary = "Get all stored versions of an advisory.",
            tags = {"Advisory"},
            description = "The versions that were replaced by a newer one, newest first, without their CSAF documents."
                    + " The current version is not in the list, see GET /api/v1/advisories/{advisoryId}. Versions the"
                    + " user may not view are left out."
    )
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "The stored versions; empty if none was replaced yet.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        array = @ArraySchema(schema =
                                @Schema(implementation = AdvisoryVersionInformationResponse.class)))),
        @ApiResponse(responseCode = "400", description = "Invalid UUID."),
        @ApiResponse(responseCode = "401", description = "Unauthorized access."),
        @ApiResponse(responseCode = "403", description = "The user has none of the roles that may read advisories."),
        @ApiResponse(responseCode = "404", description = "Advisory not found.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<?> listAdvisoryVersions(
            @PathVariable
            @Parameter(in = ParameterIn.PATH, description = "The ID of the advisory.")
            UUID advisoryId
    ) {
        LOG.debug("listAdvisoryVersions");
        try {
            return ResponseEntity.ok(advisoryService.getAdvisoryVersions(advisoryId));
        } catch (CsafException ex) {
            return ResponseEntity.status(ex.getRecommendedHttpState()).body(new ApiError(ex.getMessage()));
        }
    }

    /**
     * One stored version of an advisory.
     *
     * @param versionId the ID of the version (not of the advisory)
     * @return the version with its CSAF document
     */
    @GetMapping("/advisoryVersions/{versionId}")
    @Operation(
            summary = "Get a stored version of an advisory.",
            tags = {"Advisory"},
            description = "The CSAF document as it was when this version was replaced by a newer one. It is read-only:"
                    + " no changes are allowed and there is no revision. advisoryId is the ID of the advisory the"
                    + " version belongs to; createdAt is when the version was stored."
    )
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "The requested version.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = AdvisoryResponse.class))),
        @ApiResponse(responseCode = "400", description = "Invalid UUID."),
        @ApiResponse(responseCode = "401", description = "Unauthorized access, or the user may not view this version."),
        @ApiResponse(responseCode = "403", description = "The user has none of the roles that may read advisories."),
        @ApiResponse(responseCode = "404", description = "Version not found.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<?> readAdvisoryVersion(
            @PathVariable
            @Parameter(in = ParameterIn.PATH, description = "The ID of the version, from the list of versions.")
            UUID versionId
    ) {
        LOG.debug("readAdvisoryVersion");
        try {
            return ResponseEntity.ok(advisoryService.getAdvisoryVersion(versionId));
        } catch (CsafException ex) {
            return ResponseEntity.status(ex.getRecommendedHttpState()).body(new ApiError(ex.getMessage()));
        }
    }

    /**
     * The differences between two versions of an advisory.
     *
     * @param advisoryId the ID of the advisory
     * @param from       the ID of a stored version or 'current'
     * @param to         the ID of a stored version or 'current'
     * @return the differences between the CSAF documents
     */
    @GetMapping("/{advisoryId}/diff")
    @Operation(
            summary = "Get all differences between two versions of an advisory.",
            tags = {"Advisory"},
            description = "Compares the CSAF documents of two stored versions of an advisory, or of a stored version"
                    + " and the current one. The result is a JSON Patch (RFC 6902) that leads from one version to the"
                    + " other, extended by the old values. The user must be allowed to view both versions."
    )
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "The differences.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = AdvisoryDiffResponse.class))),
        @ApiResponse(responseCode = "400",
                description = "Invalid version (with this body), invalid advisory ID, or from is missing.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401",
                description = "The user may not view one of the versions (with this body), or is not logged in.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "403", description = "The user has none of the roles that may read advisories."),
        @ApiResponse(responseCode = "404", description = "Advisory not found, or it has no such version.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<?> diffAdvisoryVersions(
            @PathVariable
            @Parameter(in = ParameterIn.PATH, description = "The ID of the advisory.")
            UUID advisoryId,
            @RequestParam
            @Parameter(description = "The version the changes start from: the ID of a stored version, from the list of"
                    + " versions, or 'current'.", example = "0b7a3c5e-6f0e-4d53-9a52-0a3f6f1f7f11")
            String from,
            @RequestParam(defaultValue = AdvisoryService.CURRENT_VERSION)
            @Parameter(description = "The version the changes lead to: the ID of a stored version or 'current'.")
            String to
    ) {
        LOG.debug("diffAdvisoryVersions");
        try {
            return ResponseEntity.ok(advisoryService.getAdvisoryDiff(advisoryId, from, to));
        } catch (CsafException ex) {
            return ResponseEntity.status(ex.getRecommendedHttpState()).body(new ApiError(ex.getMessage()));
        } catch (DatabaseException ex) {
            LOG.error("Error reading advisory {}", advisoryId, ex);
            return ResponseEntity.internalServerError().build();
        }
    }
}
