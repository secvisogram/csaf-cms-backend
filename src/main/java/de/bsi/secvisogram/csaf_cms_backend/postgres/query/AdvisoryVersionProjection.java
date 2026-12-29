package de.bsi.secvisogram.csaf_cms_backend.postgres.query;

/**
 * Scalar values of one version snapshot of an advisory.
 * The complete CSAF JSON document is deliberately not part of this projection.
 */
public record AdvisoryVersionProjection(
        String versionId,
        String workflowState,
        String owner,
        String documentTrackingId,
        String title,
        String trackingVersion,
        String currentReleaseDate,
        String createdAt) {
}
