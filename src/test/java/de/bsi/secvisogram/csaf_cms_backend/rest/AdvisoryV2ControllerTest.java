package de.bsi.secvisogram.csaf_cms_backend.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafExceptionKey;
import de.bsi.secvisogram.csaf_cms_backend.model.CsafVersion;
import de.bsi.secvisogram.csaf_cms_backend.model.WorkflowState;
import de.bsi.secvisogram.csaf_cms_backend.model.template.DocumentTemplateDescription;
import de.bsi.secvisogram.csaf_cms_backend.model.template.DocumentTemplateService;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryInformationPageResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryPageResponse;
import de.bsi.secvisogram.csaf_cms_backend.service.AdvisoryService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(AdvisoryV2Controller.class)
public class AdvisoryV2ControllerTest {

    private static final String ROUTE = "/api/v2/advisories";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdvisoryService advisoryService;

    @MockitoBean
    private DocumentTemplateService templateService;

    @Test
    @WithMockUser
    void defaultsAndResponseShape() throws Exception {
        AdvisoryInformationPageResponse info = new AdvisoryInformationPageResponse("id-1");
        info.setWorkflowState(WorkflowState.Draft);
        info.setCves(List.of("CVE-2024-0001"));
        info.setCritical(new BigDecimal("9.8"));
        when(advisoryService.getAdvisoryPage(isNull(), eq(0), eq(50), eq(List.of())))
                .thenReturn(new AdvisoryPageResponse(List.of(info), 0, 50, 7));

        mockMvc.perform(get(ROUTE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].advisoryId").value("id-1"))
                .andExpect(jsonPath("$.items[0].cves[0]").value("CVE-2024-0001"))
                .andExpect(jsonPath("$.items[0].critical").value(9.8))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.totalElements").value(7));
    }

    @Test
    @WithMockUser
    void bindsParameters() throws Exception {
        when(advisoryService.getAdvisoryPage(eq("{}"), eq(2), eq(20), eq(List.of("title,asc", "tlp,desc"))))
                .thenReturn(new AdvisoryPageResponse(List.of(), 2, 20, 0));

        mockMvc.perform(get(ROUTE).param("expression", "{}").param("page", "2").param("size", "20")
                        .param("sort", "title,asc").param("sort", "tlp,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(2));
    }

    @Test
    @WithMockUser
    void singleSortWithDirectionIsNotSplit() throws Exception {
        when(advisoryService.getAdvisoryPage(isNull(), eq(0), eq(50), eq(List.of("title,desc"))))
                .thenReturn(new AdvisoryPageResponse(List.of(), 0, 50, 0));

        mockMvc.perform(get(ROUTE).param("sort", "title,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(50));
    }

    @Test
    @WithMockUser
    void blankSortValuesAreIgnored() throws Exception {
        when(advisoryService.getAdvisoryPage(isNull(), eq(0), eq(50), eq(List.of("tlp"))))
                .thenReturn(new AdvisoryPageResponse(List.of(), 0, 50, 0));

        mockMvc.perform(get(ROUTE).param("sort", "").param("sort", "tlp").param("sort", " "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(50));
    }

    @Test
    @WithMockUser
    void csafExceptionGivesBadRequestWithMessage() throws Exception {
        when(advisoryService.getAdvisoryPage(any(), anyInt(), anyInt(), any()))
                .thenThrow(new CsafException("Invalid sort 'x'", CsafExceptionKey.InvalidListParameter,
                        HttpStatus.BAD_REQUEST));

        mockMvc.perform(get(ROUTE).param("sort", "x"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid sort 'x'"));
    }

    private static final DocumentTemplateDescription TEMPLATE_20 =
            new DocumentTemplateDescription("min", "Minimal", "doc-min.json");
    private static final DocumentTemplateDescription TEMPLATE_21 =
            new DocumentTemplateDescription("min-21", "Minimal 2.1", "doc-min-21.json", CsafVersion.V2_1);

    @Test
    @WithMockUser
    void listAllTemplatesReturnsBothCsafVersions() throws Exception {
        when(templateService.getAllTemplates(isNull(CsafVersion.class)))
                .thenReturn(new DocumentTemplateDescription[] {TEMPLATE_20, TEMPLATE_21});

        mockMvc.perform(get(ROUTE + "/templates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].templateId").value("min"))
                .andExpect(jsonPath("$[0].csafVersion").value("2.0"))
                .andExpect(jsonPath("$[1].templateId").value("min-21"))
                .andExpect(jsonPath("$[1].csafVersion").value("2.1"));
    }

    @Test
    @WithMockUser
    void listAllTemplatesFiltersByCsafVersion() throws Exception {
        when(templateService.getAllTemplates(CsafVersion.V2_1))
                .thenReturn(new DocumentTemplateDescription[] {TEMPLATE_21});

        mockMvc.perform(get(ROUTE + "/templates").param("csafVersion", "2.1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].templateId").value("min-21"));
    }

    @Test
    @WithMockUser
    void listAllTemplatesRejectsUnsupportedCsafVersion() throws Exception {
        mockMvc.perform(get(ROUTE + "/templates").param("csafVersion", "3.0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    void readTemplateReturnsContentOrNotFound() throws Exception {
        when(templateService.getTemplate("min-21")).thenReturn(
                Optional.of(new JsonMapper().readTree("{\"document\":{\"csaf_version\":\"2.1\"}}")));
        when(templateService.getTemplate("unknown")).thenReturn(Optional.empty());

        mockMvc.perform(get(ROUTE + "/templates/min-21"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.document.csaf_version").value("2.1"));
        mockMvc.perform(get(ROUTE + "/templates/unknown"))
                .andExpect(status().isNotFound());
    }
}
