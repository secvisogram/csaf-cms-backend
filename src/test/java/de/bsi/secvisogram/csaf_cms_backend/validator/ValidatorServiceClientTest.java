package de.bsi.secvisogram.csaf_cms_backend.validator;

import static de.bsi.secvisogram.csaf_cms_backend.fixture.CsafDocumentJsonCreator.csafToRequest;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafException;
import de.bsi.secvisogram.csaf_cms_backend.exception.CsafExceptionKey;
import de.bsi.secvisogram.csaf_cms_backend.json.AdvisoryWrapper;
import de.bsi.secvisogram.csaf_cms_backend.json.VersioningType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

@ExtendWith(MockitoExtension.class)
public class ValidatorServiceClientTest {

    @Mock
    WebClient mockWebClient;

    @Mock
    WebClient.RequestBodyUriSpec requestBodyUriSpec;

    @Mock
    WebClient.RequestHeadersSpec requestHeadersSpec;

    @Mock
    WebClient.RequestBodySpec requestBodySpec;

    @Mock
    WebClient.ResponseSpec responseSpec;

    private static final String TEST_CSAF = """
            {
                "document": {
                    "category": "CSAF_BASE"
                }
            }
            """;

    @Test
    void advisoryToRequest_requestsBasicPreset() {

        final ObjectMapper jacksonMapper = new JsonMapper();
        JsonNode csaf = jacksonMapper.readTree(TEST_CSAF);
        JsonNode request = jacksonMapper.readTree(new ValidatorServiceClient().advisoryToRequest(csaf));

        assertEquals(jacksonMapper.readTree("""
                [{"type": "preset", "name": "basic"}]
                """), request.get("tests"));
        assertEquals(csaf, request.get("document"));
    }

    @Test
    void advisoryToRequest_removesCommentIdsFromRequestOnly() throws IOException, CsafException {

        final String csafWithCommentIds = """
                {
                    "document": {
                        "nodeId": "id-1",
                        "category": "CSAF_BASE",
                        "notes": [{"nodeId": "id-2", "text": "note"}]
                    }
                }
                """;
        final AdvisoryWrapper advisory = AdvisoryWrapper.createNewFromCsaf(
                csafToRequest(csafWithCommentIds), "testuser", VersioningType.Semantic.name());

        JsonNode document = new JsonMapper().readTree(new ValidatorServiceClient().advisoryToRequest(advisory))
                .at("/document/document");

        assertFalse(document.has("nodeId"));
        assertFalse(document.at("/notes/0").has("nodeId"));
        assertEquals("note", document.at("/notes/0/text").asString());
        assertEquals("id-1", advisory.getCsaf().at("/document/nodeId").asString());
        assertEquals("id-2", advisory.getCsaf().at("/document/notes/0/nodeId").asString());
    }

    @Test
    void validatorRequestJsonTest_responseWithCsafVersion() throws JacksonException {

        var resultText = """
                { "csafVersion":"2.1", "isValid":true, "tests":[] }
                """;
        assertTrue(new JsonMapper().readValue(resultText, ValidatorResponse.class).isValid());
    }

    @Test
    void validatorRequestJsonTest_minimalResponse() throws JacksonException {

        var resultText = """
                { "isValid":true,
                  "tests":[
                    {"errors":[],"infos":[],"warnings":[],"isValid":true,"name":"csaf_2_0"}]}
                """;
        final ObjectMapper jacksonMapper = new JsonMapper();
        ValidatorResponse response = jacksonMapper.readValue(resultText, ValidatorResponse.class);
        assertTrue(response.isValid());
        assertTrue(response.getTests()[0].isValid());
        assertEquals("csaf_2_0", response.getTests()[0].getName());
    }

    @Test
    void validatorRequestJsonTest() throws JacksonException {

        var resultText = """
                { "isValid":false,
                  "tests":[
                    {"errors":[{"instancePath": "document", "message": "Invalid document" }]
                    ,"infos":[]
                    ,"warnings":[]
                    ,"isValid":false
                    ,"name":"csaf_2_0"}]}
                """;
        final ObjectMapper jacksonMapper = new JsonMapper();
        ValidatorResponse response = jacksonMapper.readValue(resultText, ValidatorResponse.class);
        assertFalse(response.isValid());
        assertFalse(response.getTests()[0].isValid());
        assertEquals("csaf_2_0", response.getTests()[0].getName());
        assertEquals("document", response.getTests()[0].getErrors()[0].getInstancePath());
        assertEquals("Invalid document", response.getTests()[0].getErrors()[0].getMessage());
        assertEquals(0, response.getTests()[0].getInfos().length);
        assertEquals(0, response.getTests()[0].getWarnings().length);
    }

    @Test
    @SuppressFBWarnings(value = "RCN_REDUNDANT_NULLCHECK_WOULD_HAVE_BEEN_A_NPE",
            justification = "Bug in SpotBugs: https://github.com/spotbugs/spotbugs/issues/1338")
    public void successTest() throws IOException, CsafException {
        final ValidatorResponse response = new ValidatorResponse()
                .setTests(new ValidatorResponseTest[0]);
        final tools.jackson.databind.ObjectMapper jacksonMapper = new JsonMapper();
        final String jsonStr = jacksonMapper.writeValueAsString(response);

        try (final MockedStatic<WebClient> staticWebClient = Mockito.mockStatic(WebClient.class)) {
            staticWebClient.when(() -> WebClient.create(anyString())).thenReturn(mockWebClient);
            when(mockWebClient.post()).thenReturn(requestBodyUriSpec);
            when(requestBodyUriSpec.uri(anyString())).thenReturn(requestBodySpec);
            // Using different way because of type safety checks (see https://stackoverflow.com/questions/7366237/mockito-stubbing-methods-that-return-type-with-bounded-wild-cards)
            Mockito.doReturn(requestHeadersSpec).when(requestBodySpec).bodyValue(any());
            when(requestHeadersSpec.header(any(), any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.accept(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.acceptCharset(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.ifNoneMatch(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
            when(responseSpec.bodyToMono(ArgumentMatchers.<Class<String>>notNull())).thenReturn(Mono.just(jsonStr));

            final AdvisoryWrapper newAdvisoryNode = AdvisoryWrapper.createNewFromCsaf(
                    csafToRequest(TEST_CSAF),
                    "testuser",
                    VersioningType.Semantic.name()
            );

            ValidatorServiceClient.isAdvisoryValid("http://example.com/api/v1", newAdvisoryNode);
        }
    }

    @Test
    @SuppressFBWarnings(value = "RCN_REDUNDANT_NULLCHECK_WOULD_HAVE_BEEN_A_NPE",
            justification = "Bug in SpotBugs: https://github.com/spotbugs/spotbugs/issues/1338")
    public void malformedResponseTest() throws IOException, CsafException {
        final String jsonStr = "Not even valid json at all!";

        try (final MockedStatic<WebClient> staticWebClient = Mockito.mockStatic(WebClient.class)) {
            staticWebClient.when(() -> WebClient.create(anyString())).thenReturn(mockWebClient);
            when(mockWebClient.post()).thenReturn(requestBodyUriSpec);
            when(requestBodyUriSpec.uri(anyString())).thenReturn(requestBodySpec);
            // Using different way because of type safety checks (see https://stackoverflow.com/questions/7366237/mockito-stubbing-methods-that-return-type-with-bounded-wild-cards)
            Mockito.doReturn(requestHeadersSpec).when(requestBodySpec).bodyValue(any());
            when(requestHeadersSpec.header(any(), any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.accept(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.acceptCharset(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.ifNoneMatch(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.retrieve()).thenReturn(responseSpec);
            when(responseSpec.bodyToMono(ArgumentMatchers.<Class<String>>notNull())).thenReturn(Mono.just(jsonStr));

            final AdvisoryWrapper newAdvisoryNode = AdvisoryWrapper.createNewFromCsaf(
                    csafToRequest(TEST_CSAF),
                    "testuser",
                    VersioningType.Semantic.name()
            );

            final CsafException exception = Assertions.assertThrows(
                    CsafException.class,
                    () -> ValidatorServiceClient.isAdvisoryValid("http://example.com/api/v1", newAdvisoryNode)
            );
            assertEquals(CsafExceptionKey.ErrorAccessingValidationServer, exception.getExceptionKey());
            assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getRecommendedHttpState());
        }
    }

    @Test
    @SuppressFBWarnings(value = "RCN_REDUNDANT_NULLCHECK_WOULD_HAVE_BEEN_A_NPE",
            justification = "Bug in SpotBugs: https://github.com/spotbugs/spotbugs/issues/1338")
    public void unreachableServiceTest() throws IOException, CsafException, URISyntaxException {
        try (final MockedStatic<WebClient> staticWebClient = Mockito.mockStatic(WebClient.class)) {
            staticWebClient.when(() -> WebClient.create(anyString())).thenReturn(mockWebClient);
            when(mockWebClient.post()).thenReturn(requestBodyUriSpec);
            when(requestBodyUriSpec.uri(anyString())).thenReturn(requestBodySpec);
            // Using different way because of type safety checks (see https://stackoverflow.com/questions/7366237/mockito-stubbing-methods-that-return-type-with-bounded-wild-cards)
            Mockito.doReturn(requestHeadersSpec).when(requestBodySpec).bodyValue(any());
            when(requestHeadersSpec.header(any(), any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.accept(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.acceptCharset(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.ifNoneMatch(any())).thenReturn(requestHeadersSpec);
            when(requestHeadersSpec.retrieve()).thenThrow(new WebClientRequestException(
                new Exception("Test exception"), HttpMethod.GET, 
                new URI("http://unreachable.test"), new HttpHeaders()));

            final AdvisoryWrapper newAdvisoryNode = AdvisoryWrapper.createNewFromCsaf(
                    csafToRequest(TEST_CSAF),
                    "testuser",
                    VersioningType.Semantic.name()
            );

            final CsafException exception = Assertions.assertThrows(
                    CsafException.class,
                    () -> ValidatorServiceClient.isAdvisoryValid("http://example.com/api/v1", newAdvisoryNode)
            );
            assertEquals(CsafExceptionKey.ErrorAccessingValidationServer, exception.getExceptionKey());
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getRecommendedHttpState());
        }
    }
}
