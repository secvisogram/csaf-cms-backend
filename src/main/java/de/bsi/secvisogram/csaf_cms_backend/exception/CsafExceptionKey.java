package de.bsi.secvisogram.csaf_cms_backend.exception;

public enum CsafExceptionKey {
    AdvisoryNotFound,
    AdvisoryVersionNotFound,
    CsafHasNoDocumentNode,
    NoPermissionForAdvisory,
    InvalidDateTimeFormat,
    InvalidFilterExpression,
    InvalidListParameter,
    UnknownExportFormat,
    ExportTimeout,
    InvalidObjectType,
    AdvisoryValidationError,
    ErrorAccessingValidationServer,
    SummaryInHistoryEmpty,
    ErrorCreatingTrackingIdCounter,
    DuplicateImport,
    OutdatedImport,
    ImportVersioningTypeMismatch,
    AdvisoryNotPublished,
    TrackingIdAlreadyAssigned,
    CsafHasWrongRevision,
    InvalidVersionReference;
}
