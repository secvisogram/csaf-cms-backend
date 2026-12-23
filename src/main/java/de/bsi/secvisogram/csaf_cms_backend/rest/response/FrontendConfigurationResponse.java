package de.bsi.secvisogram.csaf_cms_backend.rest.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Allowlist of configuration settings that are relevant for the frontend.
 * Only add settings that are needed by the UI and are neither secrets nor infrastructure details.
 *
 * @param vulnId format of the vulnerability ids
 */
@Schema(name = "FrontendConfiguration", description = "Configuration settings relevant for the frontend")
public record FrontendConfigurationResponse(VulnId vulnId) {

    /**
     * Format of vulnerability ids: VULN-[infix-]counter.
     *
     * @param infix  optional infix, empty if not configured
     * @param digits     number of digits of the zero padded counter
     * @param autoassign automatic id assignment on/off
     */
    @Schema(name = "VulnIdConfiguration")
    public record VulnId(String infix, int digits, boolean autoassign) {
    }
}
