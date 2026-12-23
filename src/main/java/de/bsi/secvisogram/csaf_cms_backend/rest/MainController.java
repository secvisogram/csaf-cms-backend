package de.bsi.secvisogram.csaf_cms_backend.rest;

import de.bsi.secvisogram.csaf_cms_backend.SecvisogramApplication;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.FrontendConfigurationResponse;
import de.bsi.secvisogram.csaf_cms_backend.service.FrontendConfigurationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(SecvisogramApplication.BASE_ROUTE)
@Tag(
        name = "Main",
        description = "API for CSAF independent services"
)
public class MainController {

    private static final Logger LOG = LoggerFactory.getLogger(MainController.class);

    @Autowired
    private BuildProperties buildProperties;

    @Autowired
    private FrontendConfigurationService frontendConfigurationService;

    @GetMapping(value = "about")
    @Operation(summary = "Current version", 
      tags = {"Main"},
      description = "Get the current version of the backend service.")
    @ApiResponse(
      responseCode = "200", 
      description = "Version String as JSON", 
      content = { 
        @Content(
          mediaType = MediaType.APPLICATION_JSON_VALUE,
          schema = @Schema(title = "JSON", 
          description = "Version string as JSON."),
          examples = {
            @ExampleObject(
              name = "Version string",
              value = "{\"version\":\"x.y.z\"}"
            )
          }
        )
      }
    )
    public String about() {
        LOG.info("about");
        return "{\"version\":\"" + buildProperties.getVersion() + "\"}";
    }

    @GetMapping(value = "configuration", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Frontend configuration",
      description = "Get the configuration settings of the backend that are relevant for the frontend.")
    public FrontendConfigurationResponse configuration() {
        return frontendConfigurationService.getConfiguration();
    }
}
