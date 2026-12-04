package de.bsi.secvisogram.csaf_cms_backend.model.template;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import tools.jackson.databind.JsonNode;
import de.bsi.secvisogram.csaf_cms_backend.config.CsafRoles;
import de.bsi.secvisogram.csaf_cms_backend.model.CsafVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.nio.file.NoSuchFileException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryListQueryService;
import de.bsi.secvisogram.csaf_cms_backend.postgres.PostgresRepositoryService;

@SpringBootTest(properties = {
        "csaf.document.templates.file=./src/test/resources/de/bsi/secvisogram/csaf_cms_backend/db/model/template/allTemplates.json"
})
@SuppressFBWarnings(value = "CLI_CONSTANT_LIST_INDEX", justification = "for test it is ok")
class DocumentTemplateServiceTest {

    @MockitoBean
    private PostgresRepositoryService postgresRepositoryService;

    @MockitoBean
    private AdvisoryListQueryService advisoryListQueryService;

    @Autowired
    private DocumentTemplateService templateService;

    @Test
    @WithMockUser(username = "registered", authorities = {CsafRoles.ROLE_REGISTERED})
    void getAllTemplatesTest() throws IOException {

        DocumentTemplateDescription[] allTemplates = this.templateService.getAllTemplates();
        assertThat(allTemplates.length, equalTo(3));
        assertThat(allTemplates[0].getId(), equalTo("T1"));
        assertThat(allTemplates[0].getCsafVersion(), equalTo(CsafVersion.V2_0));
        assertThat(allTemplates[0].getDescription(), equalTo("Test Template 1"));
        assertThat(allTemplates[0].getFile(), equalTo("template1.json"));
        assertThat(allTemplates[1].getId(), equalTo("T2"));
        assertThat(allTemplates[1].getDescription(), equalTo("Test Template 2"));
        assertThat(allTemplates[1].getFile(), equalTo("template2.json"));
    }

    @Test
    @WithMockUser(username = "registered", authorities = {CsafRoles.ROLE_REGISTERED})
    void getAllTemplatesForCsafVersionTest() throws IOException {

        DocumentTemplateDescription[] csaf20 = this.templateService.getAllTemplates(CsafVersion.V2_0);
        assertThat(csaf20.length, equalTo(2));
        assertThat(csaf20[0].getId(), equalTo("T1"));
        assertThat(csaf20[1].getId(), equalTo("T2"));

        DocumentTemplateDescription[] csaf21 = this.templateService.getAllTemplates(CsafVersion.V2_1);
        assertThat(csaf21.length, equalTo(1));
        assertThat(csaf21[0].getId(), equalTo("T21"));
        assertThat(csaf21[0].getCsafVersion(), equalTo(CsafVersion.V2_1));

        assertThat(this.templateService.getAllTemplates((CsafVersion) null).length, equalTo(3));
    }

    @Test
    @WithMockUser(username = "registered", authorities = {CsafRoles.ROLE_REGISTERED})
    void getTemplatesForIdTest() throws IOException {

        var template1 = this.templateService.getTemplateFileName("T1");
        assertThat(template1.get(), equalTo("template1.json"));

        JsonNode node1 = templateService.getTemplate("T1").get();
        assertThat(node1.at("/document/title").asString(), equalTo("Test Template 1"));

        Assertions.assertThrows(NoSuchFileException.class, () -> this.templateService.getTemplate("T2"));

        var template3 = this.templateService.getTemplate("T3");
        assertThat(template3.isPresent(), is(false));
    }
}