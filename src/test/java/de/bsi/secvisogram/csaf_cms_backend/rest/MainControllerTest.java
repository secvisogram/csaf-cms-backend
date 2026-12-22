package de.bsi.secvisogram.csaf_cms_backend.rest;

import de.bsi.secvisogram.csaf_cms_backend.config.VulnIdConfiguration;
import de.bsi.secvisogram.csaf_cms_backend.service.FrontendConfigurationService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Properties;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MainController.class)
public class MainControllerTest {

    private static final String testVersion = "Test Version";

    @TestConfiguration
    public static class TestConfig {
        @Bean
        BuildProperties buildProperties() {
            Properties props = new Properties();
            props.setProperty("version", testVersion);
            return new BuildProperties(props);
        }

        @Bean
        VulnIdConfiguration vulnIdConfiguration() {
            return new VulnIdConfiguration("CVE-2000", "6");
        }

        @Bean
        FrontendConfigurationService frontendConfigurationService(VulnIdConfiguration vulnIdConfiguration) {
            return new FrontendConfigurationService(vulnIdConfiguration);
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    MainController mainController;

    @Test
    public void contextLoads() {
        Assertions.assertNotNull(mainController);
    }

    @Test
    //TODO: Check, if and how this can be removed, because the endpoint is 
    //      accessable without authentication
    @WithMockUser()
    void aboutTest() throws Exception {
      MockHttpServletRequestBuilder m = get("/api/v1/about");
        this.mockMvc.perform(m)
                .andExpect(status().isOk())
                .andExpect(content().json(String.format("{\"version\": \"%s\"}", testVersion)));

    }

    @Test
    @WithMockUser()
    void configurationTest() throws Exception {
        this.mockMvc.perform(get("/api/v1/configuration"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"vulnId\": {\"infix\": \"CVE-2000\", \"digits\": 6}}"));
    }

}
