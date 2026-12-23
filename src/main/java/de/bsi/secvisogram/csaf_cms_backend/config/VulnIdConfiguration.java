package de.bsi.secvisogram.csaf_cms_backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * Configuration of the format of vulnerability ids (/vulnerabilities[]/id):
 * {@code VULN-[<infix>-]<counter>}. Invalid values are logged and replaced by the defaults (no infix, 4 digits).
 */
@Component
public class VulnIdConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(VulnIdConfiguration.class);

    private static final int DEFAULT_DIGITS = 4;
    private static final int MAX_DIGITS = 18;

    private static final Pattern INFIX_PATTERN = Pattern.compile("^[0-9A-Za-z._]+(-[0-9A-Za-z._]+)*$");

    private final String infix;
    private final int digits;

    public VulnIdConfiguration(@Value("${csaf.vulnid.infix:}") String infix,
                               @Value("${csaf.vulnid.digits:" + DEFAULT_DIGITS + "}") String digits) {
        this.infix = parseInfix(infix);
        this.digits = parseDigits(digits);
    }

    private static String parseInfix(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty() || INFIX_PATTERN.matcher(trimmed).matches()) {
            return trimmed;
        }
        LOG.error("Invalid value '{}' for property csaf.vulnid.infix. It must be empty or match {}. "
                + "Falling back to the default (no infix).", value, INFIX_PATTERN.pattern());
        return "";
    }

    private static int parseDigits(String value) {
        try {
            int parsed = Integer.parseInt(value == null ? "" : value.trim());
            if (parsed >= 1 && parsed <= MAX_DIGITS) {
                return parsed;
            }
        } catch (NumberFormatException ex) {
            // handled below like any other invalid value
        }
        LOG.error("Invalid value '{}' for property csaf.vulnid.digits. It must be an integer between 1 and {}. "
                + "Falling back to the default ({}).", value, MAX_DIGITS, DEFAULT_DIGITS);
        return DEFAULT_DIGITS;
    }

    public String getInfix() {
        return infix;
    }

    public int getDigits() {
        return digits;
    }
}
