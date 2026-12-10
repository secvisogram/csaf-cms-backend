package de.bsi.secvisogram.csaf_cms_backend.json;

/**
 * Values of the {@code type} field in the JSON of the wrapper classes ({@link AdvisoryWrapper},
 * {@link CommentWrapper}, the audit trail wrappers). The field is not stored: in PostgreSQL each
 * type has its own table. It still tells an advisory from a version snapshot, and an advisory
 * from a comment when a wrapper is read from a stream.
 */
public enum ObjectType {
    Advisory,
    AdvisoryVersion,
    AuditTrailDocument,
    AuditTrailWorkflow,
    Comment,
    CommentAuditTrail
}
