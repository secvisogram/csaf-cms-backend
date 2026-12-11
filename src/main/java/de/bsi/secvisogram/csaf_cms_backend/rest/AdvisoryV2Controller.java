package de.bsi.secvisogram.csaf_cms_backend.rest;

import de.bsi.secvisogram.csaf_cms_backend.SecvisogramApplication;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.model.CsafVersion;
import de.bsi.secvisogram.csaf_cms_backend.model.template.DocumentTemplateService;
import de.bsi.secvisogram.csaf_cms_backend.rest.error.ApiError;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryPageResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryTemplateInfoV2Response;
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
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * Version 2 of the advisory list: paged, sorted, and filtered only on fields stored as columns.
 */
@RestController
@RequestMapping(SecvisogramApplication.BASE_ROUTE_V2 + "advisories")
@Tag(name = "Advisory", description = "API for Creating, Retrieving, Updating and Deleting of CSAF documents,"
        + " including their Versions, Comments and Workflow States.")
public class AdvisoryV2Controller {

    private static final Logger LOG = LoggerFactory.getLogger(AdvisoryV2Controller.class);

    @Autowired
    private AdvisoryService advisoryService;

    @Autowired
    private DocumentTemplateService templateService;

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
                    Sort criteria, repeatable: field or field,asc or field,desc. Fields: workflowState, owner,
                    lastUpdated, lastUpdatedBy, createdAt, trackingId, title, currentReleaseDate, trackingVersion (text order),
                    trackingStatus, category, csafVersion, tlp, initialReleaseDate, publisherName,
                    revisionHistoryLength, cvssV2Score, cvssV3Score, cvssV4Score, critical (the highest CVSS v4
                    score, else v3, else v2).
                    The CVSS fields are the highest base score over all vulnerabilities. Empty values sort last.
                    Blank values are ignored.
                    Default: lastUpdated,desc. Text fields sort by the collation of the database (e.g. under C or
                    POSIX upper case comes before lower case).""")
    public ResponseEntity<?> listAdvisoryPage(
            @RequestParam(required = false)
            @Parameter(in = ParameterIn.QUERY, name = "expression",
                    description = """
                            The filter expression in JSON format, as for GET /api/v1/advisories, but only on these
                            selectors with valueType 'Text': ["owner"], ["workflowState"], ["lastUpdated"],
                            ["lastUpdatedBy"], ["createdAt"], ["csaf","document","tracking","id"], ["csaf","document","title"],
                            ["csaf","document","tracking","current_release_date"],
                            ["csaf","document","tracking","initial_release_date"],
                            ["csaf","document","tracking","version"], ["csaf","document","tracking","status"],
                            ["csaf","document","category"], ["csaf","document","csaf_version"],
                            ["csaf","document","distribution","tlp","label"],
                            ["csaf","document","publisher","name"],
                            ["csaf","document","tracking","aliases"], ["csaf","vulnerabilities","cve"],
                            ["csaf","vulnerabilities","ids","text"]. Date-times (lastUpdated, createdAt,
                            current_release_date, initial_release_date) are ISO-8601 with offset and compared as
                            instants. On the array fields (aliases, cve, ids text) an advisory matches if any
                            element matches. Numbers, with valueType 'Decimal' and no ContainsIgnoreCase:
                            ["cvssV2Score"], ["cvssV3Score"], ["cvssV4Score"] (the highest base score over all
                            vulnerabilities, from CSAF 2.0 scores or CSAF 2.1 metrics), ["critical"] (cvssV4Score,
                            else cvssV3Score, else cvssV2Score) and ["revisionHistoryLength"]. An advisory without
                            such a value never matches.""",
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
     * The templates for new advisories, for CSAF 2.0 and CSAF 2.1.
     * Path: GET /api/v2/advisories/templates
     *
     * @param csafVersion optional CSAF version to restrict the templates to
     * @return the templates with their CSAF version
     */
    @GetMapping("/templates")
    @Operation(
            summary = "Get all authorized templates for CSAF 2.0 and CSAF 2.1.",
            tags = {"Advisory"},
            description = "Like GET /api/v1/advisories/templates, but every template carries its CSAF version and the"
                    + " list can be restricted to one version. Templates without a declared version are CSAF 2.0."
    )
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200",
                description = "List of all templates that the user can access, empty if there are none.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        array = @ArraySchema(schema = @Schema(implementation = AdvisoryTemplateInfoV2Response.class)))),
        @ApiResponse(responseCode = "400", description = "Unsupported CSAF version.",
                content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                        schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "401", description = "Unauthorized access.")
    })
    public ResponseEntity<?> listAllTemplates(
            @RequestParam(required = false)
            @Parameter(in = ParameterIn.QUERY, name = "csafVersion",
                    description = "Only templates of this CSAF version. Without it, all templates are returned.",
                    schema = @Schema(type = "string", allowableValues = {"2.0", "2.1"}))
            String csafVersion
    ) {
        LOG.debug("listAllTemplates");
        // a String, not the enum, so that an unsupported value gives the same ApiError body as the other errors
        Optional<CsafVersion> version = Optional.ofNullable(csafVersion).flatMap(CsafVersion::fromValue);
        if (csafVersion != null && version.isEmpty()) {
            return ResponseEntity.badRequest().body(new ApiError("Unsupported CSAF version, use 2.0 or 2.1"));
        }
        try {
            List<AdvisoryTemplateInfoV2Response> response = Arrays.stream(
                            templateService.getAllTemplates(version.orElse(null)))
                    .map(template -> new AdvisoryTemplateInfoV2Response(
                            template.getId(), template.getDescription(), template.getCsafVersion()))
                    .toList();
            return ResponseEntity.ok(response);
        } catch (IOException ex) {
            LOG.error("Error loading templates", ex);
            return ResponseEntity.ok(List.of());
        }
    }

    /**
     * The content of a template, for CSAF 2.0 and CSAF 2.1.
     * Path: GET /api/v2/advisories/templates/{templateId}
     *
     * @param templateId ID of the template that should be read
     * @return the requested template
     */
    @GetMapping("/templates/{templateId}")
    @Operation(
            summary = "Get template content.",
            tags = {"Advisory"},
            description = "Get the content of the template with the given templateId, a CSAF 2.0 or CSAF 2.1 document."
    )
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "JSON template for advisory"),
        @ApiResponse(responseCode = "401", description = "Unauthorized access."),
        @ApiResponse(responseCode = "404", description = "Template not found."),
        @ApiResponse(responseCode = "500", description = "Error loading template.")
    })
    public ResponseEntity<?> readTemplate(
            @PathVariable
            @Parameter(in = ParameterIn.PATH, description = "The ID of the template to read.")
            String templateId
    ) {
        LOG.debug("readTemplate");
        try {
            Optional<JsonNode> template = templateService.getTemplate(templateId);
            if (template.isPresent()) {
                return ResponseEntity.ok(template.get());
            }
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError("Template not found"));
        } catch (IOException ex) {
            LOG.error("Error loading template", ex);
            return ResponseEntity.internalServerError().build();
        }
    }
}
