package de.bsi.secvisogram.csaf_cms_backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.json.AdvisoryWrapper;
import de.bsi.secvisogram.csaf_cms_backend.postgres.entity.AdvisoryEntity;
import de.bsi.secvisogram.csaf_cms_backend.postgres.entity.AdvisoryVersionEntity;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EntityConverterTest {

    @Test
    void toVersionEntityMapsParentAdvisory() throws IOException, CsafException {
        UUID parentAdvisoryId = UUID.randomUUID();
        AdvisoryEntity parentEntity = new AdvisoryEntity();
        parentEntity.setId(parentAdvisoryId);
        AdvisoryWrapper versionWrapper = createAdvisoryWrapper();

        AdvisoryVersionEntity versionEntity = EntityConverter.toVersionEntity(versionWrapper, parentEntity);

        assertEquals(parentEntity, versionEntity.getAdvisory());
        assertEquals(parentAdvisoryId, versionEntity.getAdvisory().getId());
    }

    private AdvisoryWrapper createAdvisoryWrapper() throws IOException, CsafException {
        String json = """
                {
                  "type": "Advisory",
                  "workflowState": "Draft",
                  "owner": "test-user",
                  "versioningType": "Semantic",
                  "csaf": { "document": {} }
                }
                """;
        return AdvisoryWrapper.createFromStream(
                new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

}