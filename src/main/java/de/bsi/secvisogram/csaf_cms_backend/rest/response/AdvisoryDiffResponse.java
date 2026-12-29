package de.bsi.secvisogram.csaf_cms_backend.rest.response;

import de.bsi.secvisogram.csaf_cms_backend.model.WorkflowState;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * The differences between the CSAF documents of two versions of one advisory.
 */
@Schema(name = "AdvisoryDiff")
public record AdvisoryDiffResponse(
        @Schema(description = "The ID of the advisory.", example = "9690e3a3-614f-44be-8709-3aa8d58b6cb5")
        String advisoryId,
        @Schema(description = "The version the changes start from.")
        ComparedVersion from,
        @Schema(description = "The version the changes lead to.")
        ComparedVersion to,
        @ArraySchema(
                arraySchema = @Schema(description = "The changes as JSON Patch (RFC 6902) with the operations add,"
                        + " remove and replace, empty if there are none. Paths are relative to the CSAF document and,"
                        + " as in every JSON Patch, array indexes refer to the document after the preceding"
                        + " operations. In addition to the RFC, replace has the old value in fromValue and remove has"
                        + " the removed value in value."),
                schema = @Schema(type = "object", example = "{\"op\": \"replace\", \"path\": \"/document/title\","
                        + " \"fromValue\": \"Old title\", \"value\": \"New title\"}"))
        List<JsonNode> operations) {

    public AdvisoryDiffResponse {
        operations = List.copyOf(operations);
    }

    /**
     * One of the two compared versions.
     */
    @Schema(name = "AdvisoryDiffVersion")
    public record ComparedVersion(
            @Schema(description = "The ID of the stored version, or 'current' for the current version.",
                    example = "0b7a3c5e-6f0e-4d53-9a52-0a3f6f1f7f11")
            String ref,
            @Schema(description = "The CSAF tracking version.", example = "1.0.0")
            String trackingVersion,
            @Schema(description = "The value of the document at document/tracking/current_release_date.",
                    example = "2026-10-26T09:15:30.123Z")
            String currentReleaseDate,
            @Schema(description = "The workflow state of this version.", example = "Published")
            WorkflowState workflowState) {
    }
}
