package de.bsi.secvisogram.csaf_cms_backend.db;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.in;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import de.bsi.secvisogram.csaf_cms_backend.fixture.TestModelRoot;
import de.bsi.secvisogram.csaf_cms_backend.json.AdvisoryWrapper;

import java.util.List;

import org.junit.jupiter.api.Test;

public class AuditTrailTest {

    @Test
    public void calculateJsonDiff_replaceAValue()  {

        ObjectMapper mapper = new JsonMapper();

        JsonNode source = mapper.valueToTree(new TestModelRoot().setFirstString("xxx").setSecondString("BBB"));
        JsonNode target = mapper.valueToTree(new TestModelRoot().setFirstString("xxx").setSecondString("AAA"));

        JsonNode patch = AdvisoryWrapper.calculateJsonDiff(source, target);
        assertThat(patch.get(0).get("op").asString(), equalTo("replace"));
        assertThat(patch.get(0).get("path").asString(), equalTo("/secondString"));
        assertThat(patch.get(0).get("value").asString(), equalTo("AAA"));

    }

    @Test
    public void calculateJsonDiff_applyJsonPatch()  {

        ObjectMapper mapper = new JsonMapper();

        JsonNode source = mapper.valueToTree(new TestModelRoot().setFirstString("xxx").setSecondString("BBB"));
        JsonNode target = mapper.valueToTree(new TestModelRoot().setFirstString("xxx").setSecondString("AAA"));

        JsonNode patch = AdvisoryWrapper.calculateJsonDiff(source, target);
        JsonNode patchedSource = AdvisoryWrapper.applyJsonPatchToNode(patch, source);
        assertThat(patchedSource.get("secondString").asString(), equalTo("AAA"));
    }

    @Test
    public void calculateReadableJsonDiff_showsOldValuesAndNoMoves() {
        ObjectMapper mapper = new JsonMapper();
        JsonNode source = mapper.readTree("""
                {
                  "title": "old",
                  "a": [{"x": 1}, {"x": 2}],
                  "gone": "g"
                }
                """);
        JsonNode target = mapper.readTree("""
                {
                  "title": "new",
                  "a": [{"x": 2}, {"x": 1}],
                  "moved": "g"
                }
                """);

        JsonNode patch = AdvisoryWrapper.calculateReadableJsonDiff(source, target);

        assertThat(patch.size(), equalTo(5));

        for (JsonNode operation : patch) {
            String op = operation.get("op").asString();
            assertThat(op, is(in(List.of("add", "remove", "replace"))));
            assertTrue(operation.has("value"));
            // if op is "replace" then it has fromValue:
            assertThat(operation.has("fromValue"), is(op.equals("replace")));
        }
        assertThat(patch, hasItem(mapper.readTree("""
                {"op": "replace", "path": "/title", "fromValue": "old", "value": "new"}
                """)));
        assertThat(patch, hasItem(mapper.readTree("""
                {"op": "remove", "path": "/gone", "value": "g"}
                """)));
        assertThat(AdvisoryWrapper.applyJsonPatchToNode(patch, source), equalTo(target));
    }

    @Test
    public void calculateReadableJsonDiff_identicalDocuments() {
        JsonNode node = new JsonMapper().readTree("""
                {"a": [1, 2]}
                """);
        assertTrue(AdvisoryWrapper.calculateReadableJsonDiff(node, node.deepCopy()).isEmpty());
    }
}
