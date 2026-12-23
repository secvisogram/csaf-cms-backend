package de.bsi.secvisogram.csaf_cms_backend.service;

import de.bsi.secvisogram.csaf_cms_backend.config.VulnIdConfiguration;
import de.bsi.secvisogram.csaf_cms_backend.rest.response.FrontendConfigurationResponse;
import org.springframework.stereotype.Service;

/**
 * Collects the configuration settings that are handed to the frontend.
 * To expose a new setting, add it to {@link FrontendConfigurationResponse} and map it here.
 */
@Service
public class FrontendConfigurationService {

    private final VulnIdConfiguration vulnIdConfiguration;

    public FrontendConfigurationService(VulnIdConfiguration vulnIdConfiguration) {
        this.vulnIdConfiguration = vulnIdConfiguration;
    }

    /**
     * Builds the frontend configuration from the effective (validated) settings.
     *
     * @return the configuration settings relevant for the frontend
     */
    public FrontendConfigurationResponse getConfiguration() {
        return new FrontendConfigurationResponse(vulnId());
    }

    private FrontendConfigurationResponse.VulnId vulnId() {
        return new FrontendConfigurationResponse.VulnId(vulnIdConfiguration.getInfix(), vulnIdConfiguration.getDigits(),
                vulnIdConfiguration.isAutoAssign());
    }
}
