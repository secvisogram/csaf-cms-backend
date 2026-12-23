package de.bsi.secvisogram.csaf_cms_backend.rest;

import de.bsi.secvisogram.csaf_cms_backend.config.VulnIdConfiguration;
import de.bsi.secvisogram.csaf_cms_backend.service.FrontendConfigurationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Properties;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Checks the frontend configuration for an empty infix and the default number of digits. */
@WebMvcTest(value = MainController.class, properties = {"csaf.vulnid.infix=", "csaf.vulnid.digits=4"})
@Import({VulnIdConfiguration.class, FrontendConfigurationService.class})
class MainControllerDefaultConfigurationTest {

    @TestConfiguration
    static class TestConfig {
        @Bean
        BuildProperties buildProperties() {
            return new BuildProperties(new Properties());
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser()
    void configurationReturnsDefaults() throws Exception {
        this.mockMvc.perform(get("/api/v1/configuration"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"vulnId\": {\"infix\": \"\", \"digits\": 4, \"autoassign\": true}}"));
    }
}
