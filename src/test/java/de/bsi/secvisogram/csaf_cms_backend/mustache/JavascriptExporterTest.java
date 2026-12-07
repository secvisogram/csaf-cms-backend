package de.bsi.secvisogram.csaf_cms_backend.mustache;

import java.io.IOException;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import de.bsi.secvisogram.csaf_cms_backend.postgres.query.AdvisoryListQueryService;
import de.bsi.secvisogram.csaf_cms_backend.postgres.PostgresRepositoryService;

@SpringBootTest(properties = {
        "csaf.document.templates.companyLogoPath=./src/test/resources/eXXcellent_solutions.png"
})
class JavascriptExporterTest {

    @MockitoBean
    private PostgresRepositoryService postgresRepositoryService;

    @MockitoBean
    private AdvisoryListQueryService advisoryListQueryService;

    private static final String json = """
            {
              "document": {
                "category": "generic_csaf",
                "csaf_version": "2.0",
                "publisher": {
                  "category": "coordinator",
                  "name": "exccellent",
                  "namespace": "https://exccellent.de"
                },
                "title": "TestRSc",
                "tracking": {
                  "current_release_date": "2022-01-11T11:00:00.000Z",
                  "id": "exxcellent-2021AB123",
                  "initial_release_date": "2022-01-12T11:00:00.000Z",
                  "revision_history": [
                    {
                      "date": "2022-01-12T11:00:00.000Z",
                      "number": "0.0.1",
                      "summary": "Test rsvSummary"
                    }
                  ],
                  "status": "draft",
                  "version": "0.0.1",
                  "generator": {
                    "date": "2022-01-11T04:07:27.246Z",
                    "engine": {
                      "version": "1.10.0",
                      "name": "Secvisogram"
                    }
                  }
                },
                "acknowledgments": [
                  {
                    "names": [
                      "Rainer",
                      "Gregor",
                      "Timo"
                    ],
                    "organization": "exxcellent contribute",
                    "summary": "Summary 1234",
                    "urls": [
                      "https://exccellent.de",
                      "https:/heise.de"
                    ]
                  }
                ]
              }
            }
            """;

    @Autowired
    private JavascriptExporter javascriptExporter;


    @Test
    void createHtmlUsesCsaf20Template() throws IOException {
        String html = this.javascriptExporter.createHtml(json);
        Assertions.assertTrue(html.startsWith("<!DOCTYPE html>"));
        Assertions.assertTrue(html.contains("<h1>exxcellent-2021AB123: TestRSc</h1>"));
        Assertions.assertTrue(html.contains("CVSSv3.1 Base Score: 0"));
        Assertions.assertTrue(html.contains("<img class=\"logo\""));
    }

    @Test
    void createHtmlUsesCsaf21Template() throws IOException {
        String csaf21Json = """
                {
                  "document": {"csaf_version":"2.1", "category":"csaf_base", "title":"CSAF 2.1 test",
                    "tracking":{"id":"CVE-2026-0001","version":"1","status":"draft"}},
                  "product_tree":{"full_product_names":[{"product_id":"P1","name":"Example product"}]},
                  "vulnerabilities":[{"title":"Test vulnerability","metrics":[{"content":{"cvss_v4":{"version":"4.0","baseScore":9.1,"vectorString":"CVSS:4.0/AV:N"}}}]}]
                }
                """;

        String html = this.javascriptExporter.createHtml(csaf21Json);

        Assertions.assertTrue(html.startsWith("<!DOCTYPE html>"));
        Assertions.assertTrue(html.contains("<h1>CVE-2026-0001: CSAF 2.1 test</h1>"));
        Assertions.assertTrue(html.contains("CVSSv4.0 Base Score: 9.1"));
        Assertions.assertFalse(html.contains("CVSSv3.1 Base Score: 0"));
        Assertions.assertTrue(html.contains("<img class=\"logo\""));
    }
}