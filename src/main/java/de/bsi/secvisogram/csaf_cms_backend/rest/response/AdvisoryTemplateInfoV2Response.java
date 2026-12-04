package de.bsi.secvisogram.csaf_cms_backend.rest.response;

import de.bsi.secvisogram.csaf_cms_backend.model.CsafVersion;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Entry in a list of advisory template information items, including the CSAF version of the template
 */
@Schema(name = "AdvisoryTemplateInformationV2")
public class AdvisoryTemplateInfoV2Response extends AdvisoryTemplateInfoResponse {

    private final CsafVersion csafVersion;

    public AdvisoryTemplateInfoV2Response(String templateId, String templateDescription, CsafVersion csafVersion) {
        super(templateId, templateDescription);
        this.csafVersion = csafVersion;
    }

    @Schema(description = "The CSAF version of the template.", example = "2.1")
    public CsafVersion getCsafVersion() {
        return csafVersion;
    }
}
