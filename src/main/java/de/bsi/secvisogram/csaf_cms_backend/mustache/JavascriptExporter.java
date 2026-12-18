package de.bsi.secvisogram.csaf_cms_backend.mustache;

import jakarta.annotation.Nonnull;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.commons.codec.binary.Base64;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.io.IOAccess;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Render CSAF advisory HTML using the version-aware Secvisogram html-template package.
 */
@Service
public class JavascriptExporter {

    private static final Logger LOG = LoggerFactory.getLogger(JavascriptExporter.class);
    private static final String RENDERER_BUNDLE = "html-template-bundle.mjs";

    @org.springframework.beans.factory.annotation.Value("${csaf.document.templates.companyLogoPath}")
    private String companyLogoPath;

    /**
     * Create an HTML export from the provided advisory document.
     * CSAF 2.1 documents use the 2.1 renderer; other or missing version values use 2.0.
     *
     * @param advisoryJson the advisory document as JSON
     * @return the rendered HTML document
     * @throws IOException if the JSON cannot be read or the renderer fails
     */
    public String createHtml(@Nonnull final String advisoryJson) throws IOException {
        JsonNode advisory = new JsonMapper().readTree(advisoryJson);
        JsonNode csafVersion = advisory.path("document").path("csaf_version");
        boolean isCsaf21 = csafVersion.isString() && "2.1".equals(csafVersion.asString());
        String logoJson = createLogoJson();
        Path tempDir = Files.createTempDirectory("csaf-html-template");
        try {
            LOG.debug("Created CSAF HTML renderer directory: {}", tempDir);
            copyResource(RENDERER_BUNDLE, tempDir.resolve(RENDERER_BUNDLE));
            try (Context jsContext = Context.newBuilder("js")
                    .allowExperimentalOptions(true)
                    .allowIO(IOAccess.ALL)
                    .option("js.esm-eval-returns-exports", "true")
                    .currentWorkingDirectory(tempDir)
                    .build()) {
                try (InputStream bundleResource = Files.newInputStream(tempDir.resolve(RENDERER_BUNDLE));
                     Reader bundleReader = new InputStreamReader(bundleResource, StandardCharsets.UTF_8)) {
                    Value exports = jsContext.eval(Source.newBuilder("js", bundleReader, RENDERER_BUNDLE)
                            .mimeType("application/javascript+module")
                            .build());
                    Value renderFunction = exports.getMember("renderCsafHtml");
                    Object rendered = renderFunction.execute(advisoryJson, logoJson);
                    return rendered.toString();
                }
            }
        } catch (RuntimeException e) {
            LOG.error("Could not render CSAF {} HTML export", isCsaf21 ? "2.1" : "2.0", e);
            throw new IOException("Could not render CSAF " + (isCsaf21 ? "2.1" : "2.0") + " HTML export", e);
        } finally {
            try {
                FileSystemUtils.deleteRecursively(tempDir);
            } catch (IOException e) {
                LOG.warn("Could not delete temporary CSAF HTML renderer directory: {}", tempDir, e);
            }
        }
    }

    private static void copyResource(@Nonnull final String resourceName, @Nonnull final Path target) throws IOException {
        try (InputStream resource = JavascriptExporter.class.getResourceAsStream(resourceName)) {
            if (resource == null) {
                throw new IOException("Missing CSAF HTML renderer resource: " + resourceName);
            }
            Files.copy(resource, target);
        }
    }

    private String createLogoJson() throws IOException {
        if (this.companyLogoPath == null || this.companyLogoPath.isBlank()) {
            LOG.info("The company logo path was not set, export result will not contain a logo.");
            return null;
        }
        final Path logoPath = Path.of(this.companyLogoPath);
        final MediaType logoMediaType = determineMediaTypeOfLogo(logoPath);
        final byte[] encoded = Base64.encodeBase64(Files.readAllBytes(logoPath));
        final String data = new String(encoded, StandardCharsets.US_ASCII);
        final ObjectNode node = new JsonMapper().createObjectNode();
        node.put("mediaType", logoMediaType.toString());
        node.put("data", data);
        return node.toString();
    }

    static MediaType determineMediaTypeOfLogo(@Nonnull final Path path) {
        final Path filename = path.getFileName();
        if (filename != null) {
            final String fileName = filename.toString().toLowerCase();
            if (fileName.endsWith(".png")) {
                return MediaType.IMAGE_PNG;
            } else if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) {
                return MediaType.IMAGE_JPEG;
            }
            throw new IllegalArgumentException("Unknown company logo format: " + fileName);
        }
        throw new IllegalArgumentException("Got empty path");
    }
}
