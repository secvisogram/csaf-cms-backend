package de.bsi.secvisogram.csaf_cms_backend.rest.response;

import de.bsi.secvisogram.csaf_cms_backend.model.WorkflowState;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * An entry in the list of the stored versions of one advisory.
 */
@Schema(name = "AdvisoryVersionInformation")
public record AdvisoryVersionInformationResponse(
        @Schema(description = "The unique ID of the version. It is not the ID of an advisory.",
                example = "0b7a3c5e-6f0e-4d53-9a52-0a3f6f1f7f11")
        String versionId,
        @Schema(description = "The ID of the advisory this is a version of.",
                example = "9690e3a3-614f-44be-8709-3aa8d58b6cb5")
        String advisoryId,
        @Schema(description = "The CSAF tracking version.", example = "1.0.0")
        String trackingVersion,
        @Schema(description = "The CSAF tracking ID.", example = "RHBA-2019_0024")
        String documentTrackingId,
        @Schema(description = "The CSAF title of this version.",
                example = "Cisco IPv6 Crafted Packet Denial of Service Vulnerability")
        String title,
        @Schema(description = "The workflow state when the version was stored.", example = "Published")
        WorkflowState workflowState,
        @Schema(description = "The owner when the version was stored.", example = "Mustermann")
        String owner,
        @Schema(description = "The value of the document at document/tracking/current_release_date.",
                example = "2026-10-26T09:15:30.123Z")
        String currentReleaseDate,
        @Schema(description = "When the version was stored, i.e. replaced by a newer one. ISO-8601 instant.",
                example = "2026-11-26T09:15:30.123456Z")
        String createdAt) {
}
