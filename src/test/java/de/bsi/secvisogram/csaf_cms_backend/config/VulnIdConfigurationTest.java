package de.bsi.secvisogram.csaf_cms_backend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class VulnIdConfigurationTest {

    private static final Pattern ID_PATTERN = Pattern.compile("^VULN-[0-9A-Za-z._-]+$");

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "A", "a.b_c", "CVE-2000", "A-B-C", "1-2", "A.-B", " CVE-2000 "})
    void validInfixYieldsValidIds(String infix) {
        for (String digits : new String[] {"1", "4", "10", "18"}) {
            VulnIdConfiguration config = new VulnIdConfiguration(infix, digits, "false");
            String id = "VULN-" + (config.getInfix().isEmpty() ? "" : config.getInfix() + "-")
                    + "1".repeat(config.getDigits());
            assertTrue(ID_PATTERN.matcher(id).matches(), id);
            assertTrue(id.length() >= 6, id);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"-A", "A-", "A--B", "A B", "-", "--", "A/B", "A_ö", "A\nB", "-A-"})
    void invalidInfixFallsBackToEmpty(String infix) {
        VulnIdConfiguration config = new VulnIdConfiguration(infix, "6", "false");
        assertEquals("", config.getInfix());
        assertEquals(6, config.getDigits());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc", "", " ", "1.5", "19", "99999999999"})
    @NullSource
    void invalidDigitsFallBackToDefault(String digits) {
        VulnIdConfiguration config = new VulnIdConfiguration("CVE-2000", digits, "false");
        assertEquals(4, config.getDigits());
        assertEquals("CVE-2000", config.getInfix());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "18"})
    void digitsBoundsAreAccepted(String digits) {
        assertEquals(Integer.parseInt(digits), new VulnIdConfiguration("", digits, "false").getDigits());
    }

    @Test
    void invalidPropertiesDoNotPreventStartup() {
        new ApplicationContextRunner()
                .withUserConfiguration(VulnIdConfiguration.class)
                .withPropertyValues("csaf.vulnid.infix=A--B", "csaf.vulnid.digits=0")
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    VulnIdConfiguration config = context.getBean(VulnIdConfiguration.class);
                    assertEquals("", config.getInfix());
                    assertEquals(4, config.getDigits());
                });
    }

    @Test
    void defaultsWithoutProperties() {
        new ApplicationContextRunner()
                .withUserConfiguration(VulnIdConfiguration.class)
                .run(context -> {
                    VulnIdConfiguration config = context.getBean(VulnIdConfiguration.class);
                    assertEquals("", config.getInfix());
                    assertEquals(4, config.getDigits());
                });
    }

    @Test
    void validPropertiesAreApplied() {
        new ApplicationContextRunner()
                .withUserConfiguration(VulnIdConfiguration.class)
                .withPropertyValues("csaf.vulnid.infix=CVE-2000", "csaf.vulnid.digits=6")
                .run(context -> {
                    VulnIdConfiguration config = context.getBean(VulnIdConfiguration.class);
                    assertEquals("CVE-2000", config.getInfix());
                    assertEquals(6, config.getDigits());
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "FALSE", " false "})
    void autoAssignFalseIsAccepted(String value) {
        assertFalse(new VulnIdConfiguration("", "4", value).isAutoAssign());
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "abc", "", " ", "1", "yes"})
    @NullSource
    void autoAssignOtherValuesYieldTrue(String value) {
        assertTrue(new VulnIdConfiguration("", "4", value).isAutoAssign());
    }

    @Test
    void autoAssignPropertyIsApplied() {
        new ApplicationContextRunner()
                .withUserConfiguration(VulnIdConfiguration.class)
                .withPropertyValues("csaf.vulnid.autoassign=false")
                .run(context -> assertFalse(context.getBean(VulnIdConfiguration.class).isAutoAssign()));
        new ApplicationContextRunner()
                .withUserConfiguration(VulnIdConfiguration.class)
                .run(context -> assertTrue(context.getBean(VulnIdConfiguration.class).isAutoAssign()));
    }
}