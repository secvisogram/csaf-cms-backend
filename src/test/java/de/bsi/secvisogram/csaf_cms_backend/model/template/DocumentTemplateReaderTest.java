package de.bsi.secvisogram.csaf_cms_backend.model.template;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

import static org.junit.jupiter.api.Assertions.assertThrows;

import de.bsi.secvisogram.csaf_cms_backend.model.CsafVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;

@SuppressFBWarnings(value = "CLI_CONSTANT_LIST_INDEX", justification = "for test it is ok")
public class DocumentTemplateReaderTest {

    @Test
    public void json2TemplateDescriptions() throws JacksonException {

        var templatesString = """
                [{ "id": "T1",
                   "description":"Test Template 1",
                   "file":"C:/Project/file1.json"
                 },
                 { "id": "T2",
                   "description":"Test Template 2",
                   "file":"C:/Project/file2.json"
                 }
                ]""";

        DocumentTemplateDescription[] templates = DocumentTemplateReader.json2TemplateDescriptions(templatesString);
        assertThat(templates.length, equalTo(2));
        assertThat(templates[0].getId(), equalTo("T1"));
        assertThat(templates[0].getDescription(), equalTo("Test Template 1"));
        assertThat(templates[0].getFile(), equalTo("C:/Project/file1.json"));
        assertThat(templates[1].getId(), equalTo("T2"));
        assertThat(templates[1].getDescription(), equalTo("Test Template 2"));
        assertThat(templates[1].getFile(), equalTo("C:/Project/file2.json"));
    }

    @Test
    public void json2TemplateDescriptionsCsafVersion() throws JacksonException {

        var templatesString = """
                [{ "id": "T1", "description":"No version", "file":"file1.json" },
                 { "id": "T2", "description":"CSAF 2.0", "file":"file2.json", "csafVersion": "2.0" },
                 { "id": "T3", "description":"CSAF 2.1", "file":"file3.json", "csafVersion": "2.1" }
                ]""";

        DocumentTemplateDescription[] templates = DocumentTemplateReader.json2TemplateDescriptions(templatesString);
        assertThat(templates[0].getCsafVersion(), equalTo(CsafVersion.V2_0));
        assertThat(templates[1].getCsafVersion(), equalTo(CsafVersion.V2_0));
        assertThat(templates[2].getCsafVersion(), equalTo(CsafVersion.V2_1));
    }

    @Test
    public void json2TemplateDescriptionsUnsupportedCsafVersion() {

        var templatesString = """
                [{ "id": "T1", "description":"CSAF 3.0", "file":"file1.json", "csafVersion": "3.0" }]""";

        assertThrows(JacksonException.class, () -> DocumentTemplateReader.json2TemplateDescriptions(templatesString));
    }

}
