package io.github.ruyxx.confighub.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ValueCheckTest {

    private static final List<String> LINES = Arrays.asList(
        "general {",
        "    B:flag=true",
        "    # [range: 1 ~ 128, default: 64]",
        "    I:count=64",
        "    # [range: 0.0 ~ 1.0, default: 0.5]",
        "    D:chance=0.5",
        "    I:free=3",
        "    S:text=hi",
        "}");

    @Test
    void booleans() throws ConfigParseException {
        assertNull(ValueCheck.problem(property(0), "FALSE"));
        assertEquals("Must be true or false", ValueCheck.problem(property(0), "yes"));
    }

    @Test
    void integersWithRange() throws ConfigParseException {
        assertNull(ValueCheck.problem(property(1), " 128 "));
        assertEquals("Must be between 1 and 128", ValueCheck.problem(property(1), "0"));
        assertEquals("Must be a whole number", ValueCheck.problem(property(1), "1.5"));
        // Forge stores ints as Java int, so a value past 2^31 - 1 would fail to load.
        assertEquals("Must be a whole number", ValueCheck.problem(property(3), "3000000000"));
        assertNull(ValueCheck.problem(property(3), "-5"));
    }

    @Test
    void doublesWithRange() throws ConfigParseException {
        assertNull(ValueCheck.problem(property(2), "0.75"));
        assertEquals("Must be between 0 and 1", ValueCheck.problem(property(2), "1.5"));
        assertEquals("Must be a number", ValueCheck.problem(property(2), "half"));
    }

    @Test
    void stringsAcceptAnything() throws ConfigParseException {
        assertNull(ValueCheck.problem(property(4), ""));
    }

    private static ConfigProperty property(int index) throws ConfigParseException {
        return ForgeConfigParser.parse(LINES)
            .get(0)
            .getProperties()
            .get(index);
    }
}
