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
import de.bsi.secvisogram.csaf_cms_backend.model.WorkflowState;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryDiffResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryDiffResponse.ComparedVersion;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryInformationPageResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryPageResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryResponse;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.AdvisoryVersionInformationResponse;
import de.bsi.secvisogram.csaf_cms_backend.service.AdvisoryService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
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
    private static final UUID ADVISORY_ID = UUID.fromString("9690e3a3-614f-44be-8709-3aa8d58b6cb5");
    private static final UUID VERSION_ID = UUID.fromString("0b7a3c5e-6f0e-4d53-9a52-0a3f6f1f7f11");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdvisoryService advisoryService;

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

    @Test
    @WithMockUser
    void listsTheVersionsOfAnAdvisory() throws Exception {
        when(advisoryService.getAdvisoryVersions(ADVISORY_ID)).thenReturn(List.of(
                new AdvisoryVersionInformationResponse(VERSION_ID.toString(), ADVISORY_ID.toString(), "1.0.0",
                        "ID-1", "Title", WorkflowState.Published, "author1", "2024-01-01T00:00:00Z",
                        "2024-02-01T00:00:00Z")));

        mockMvc.perform(get(ROUTE + "/{id}/advisoryVersions", ADVISORY_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].versionId").value(VERSION_ID.toString()))
                .andExpect(jsonPath("$[0].advisoryId").value(ADVISORY_ID.toString()))
                .andExpect(jsonPath("$[0].trackingVersion").value("1.0.0"))
                .andExpect(jsonPath("$[0].workflowState").value("Published"));
    }

    @Test
    @WithMockUser
    void versionsOfAnUnknownAdvisoryGiveNotFound() throws Exception {
        when(advisoryService.getAdvisoryVersions(ADVISORY_ID)).thenThrow(
                new CsafException("no advisory", CsafExceptionKey.AdvisoryNotFound, HttpStatus.NOT_FOUND));

        mockMvc.perform(get(ROUTE + "/{id}/advisoryVersions", ADVISORY_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("no advisory"));
    }

    @Test
    @WithMockUser
    void readsOneVersion() throws Exception {
        when(advisoryService.getAdvisoryVersion(VERSION_ID)).thenReturn(new AdvisoryResponse(ADVISORY_ID.toString(),
                WorkflowState.Published, new JsonMapper().readTree("{\"document\": {\"title\": \"Old\"}}")));

        mockMvc.perform(get(ROUTE + "/advisoryVersions/{id}", VERSION_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advisoryId").value(ADVISORY_ID.toString()))
                .andExpect(jsonPath("$.csaf.document.title").value("Old"))
                .andExpect(jsonPath("$.changeable").value(false));
    }

    @Test
    @WithMockUser
    void unknownOrForbiddenVersionGivesTheStatusOfTheException() throws Exception {
        when(advisoryService.getAdvisoryVersion(VERSION_ID))
                .thenThrow(new CsafException("no version", CsafExceptionKey.AdvisoryVersionNotFound,
                        HttpStatus.NOT_FOUND))
                .thenThrow(new CsafException("not allowed", CsafExceptionKey.NoPermissionForAdvisory,
                        HttpStatus.UNAUTHORIZED));

        mockMvc.perform(get(ROUTE + "/advisoryVersions/{id}", VERSION_ID)).andExpect(status().isNotFound());
        mockMvc.perform(get(ROUTE + "/advisoryVersions/{id}", VERSION_ID)).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void invalidUuidGivesBadRequest() throws Exception {
        mockMvc.perform(get(ROUTE + "/no-uuid/advisoryVersions")).andExpect(status().isBadRequest());
        mockMvc.perform(get(ROUTE + "/advisoryVersions/no-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    void diffComparesWithTheCurrentVersionByDefault() throws Exception {
        when(advisoryService.getAdvisoryDiff(ADVISORY_ID, VERSION_ID.toString(), "current"))
                .thenReturn(new AdvisoryDiffResponse(ADVISORY_ID.toString(),
                        new ComparedVersion(VERSION_ID.toString(), "1.0.0", "2022-01-01T00:00:00Z",
                                WorkflowState.Published),
                        new ComparedVersion("current", "1.0.1-1", "2022-01-01T00:00:00Z", WorkflowState.Draft),
                        List.of(new JsonMapper().readTree("{\"op\": \"replace\", \"path\": \"/document/title\","
                                + " \"fromValue\": \"Old\", \"value\": \"New\"}"))));

        mockMvc.perform(get(ROUTE + "/{id}/diff", ADVISORY_ID).param("from", VERSION_ID.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.advisoryId").value(ADVISORY_ID.toString()))
                .andExpect(jsonPath("$.from.trackingVersion").value("1.0.0"))
                .andExpect(jsonPath("$.to.ref").value("current"))
                .andExpect(jsonPath("$.to.workflowState").value("Draft"))
                .andExpect(jsonPath("$.operations.length()").value(1))
                .andExpect(jsonPath("$.operations[0].fromValue").value("Old"));
    }

    @Test
    @WithMockUser
    void diffErrorGivesTheStatusOfTheException() throws Exception {
        when(advisoryService.getAdvisoryDiff(ADVISORY_ID, "current", VERSION_ID.toString()))
                .thenThrow(new CsafException("no version", CsafExceptionKey.AdvisoryVersionNotFound,
                        HttpStatus.NOT_FOUND))
                .thenThrow(new CsafException("not allowed", CsafExceptionKey.NoPermissionForAdvisory,
                        HttpStatus.UNAUTHORIZED));

        mockMvc.perform(get(ROUTE + "/{id}/diff", ADVISORY_ID).param("from", "current")
                        .param("to", VERSION_ID.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("no version"));
        mockMvc.perform(get(ROUTE + "/{id}/diff", ADVISORY_ID).param("from", "current")
                        .param("to", VERSION_ID.toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("not allowed"));
    }

    @Test
    @WithMockUser
    void diffNeedsFromAndAValidAdvisoryId() throws Exception {
        mockMvc.perform(get(ROUTE + "/{id}/diff", ADVISORY_ID)).andExpect(status().isBadRequest());
        mockMvc.perform(get(ROUTE + "/no-uuid/diff").param("from", "current")).andExpect(status().isBadRequest());
    }
}
