package de.bsi.secvisogram.csaf_cms_backend.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import java.util.Optional;

/**
 * The CSAF versions supported for documents and templates. In JSON, the version is its number, e.g. "2.1".
 */
public enum CsafVersion {

    V2_0("2.0"),
    V2_1("2.1");

    private final String value;

    CsafVersion(String value) {
        this.value = value;
    }

    /**
     * The version number as used in the field csaf_version of a CSAF document
     *
     * @return the version number, e.g. "2.1"
     */
    @JsonValue
    public String getValue() {
        return value;
    }

    /**
     * Find the version with the given number
     *
     * @param value the version number, e.g. "2.1"
     * @return the version, empty if the number is not a supported CSAF version
     */
    public static Optional<CsafVersion> fromValue(String value) {
        return Arrays.stream(values()).filter(version -> version.value.equals(value)).findFirst();
    }

    /**
     * Deserialization of the version number, e.g. "2.1"
     *
     * @param value the version number
     * @return the version
     * @throws IllegalArgumentException if the number is not a supported CSAF version
     */
    @JsonCreator
    static CsafVersion fromJson(String value) {
        return fromValue(value).orElseThrow(() -> new IllegalArgumentException("Unsupported CSAF version: " + value));
    }
}
