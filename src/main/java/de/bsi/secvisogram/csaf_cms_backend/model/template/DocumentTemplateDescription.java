package de.bsi.secvisogram.csaf_cms_backend.model.template;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import de.bsi.secvisogram.csaf_cms_backend.model.CsafVersion;

/**
 * Description of a  prefilled CSAF documents as templates for a new CSAF documents
 */
public class DocumentTemplateDescription {

    /** CSAF version of templates that do not declare one. */
    public static final CsafVersion DEFAULT_CSAF_VERSION = CsafVersion.V2_0;

    private final String id;
    private final String description;

    private final String file;

    private final CsafVersion csafVersion;

    public DocumentTemplateDescription(String id, String description, String file) {
        this(id, description, file, DEFAULT_CSAF_VERSION);
    }

    @JsonCreator
    public DocumentTemplateDescription(
            @JsonProperty("id") String id,
            @JsonProperty("description") String description,
            @JsonProperty("file") String file,
            @JsonProperty("csafVersion") CsafVersion csafVersion) {
        this.id = id;
        this.description = description;
        this.file = file;
        this.csafVersion = csafVersion;
    }

    /**
     * The CSAF version of the template, CSAF 2.0 if the template description does not declare one
     * @return the CSAF version
     */
    public CsafVersion getCsafVersion() {
        return csafVersion == null ? DEFAULT_CSAF_VERSION : csafVersion;
    }

    /**
     * The unique id of the template
     * @return the id
     */
    public String getId() {
        return id;
    }

    /**
     * The description of the template displayed in the client
     * @return the description
     */
    public String getDescription() {
        return description;
    }

    /**
     * The path to the file with the content of the CSAF document
     * @return the file
     */
    public String getFile() {
        return file;
    }
}
