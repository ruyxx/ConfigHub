package io.github.ruyxx.confighub.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ForgeConfigParserTest {

    /** A file in the exact layout Forge 1.7.10's Configuration.save() writes. */
    private static final List<String> FORGE_FILE = Arrays.asList(
        "# Configuration file", // 0
        "", // 1
        "~CONFIG_VERSION: 1.2", // 2
        "", // 3
        "##########################################################################################################", // 4
        "# general", // 5
        "#--------------------------------------------------------------------------------------------------------#", // 6
        "# Main settings of the mod.", // 7
        "##########################################################################################################", // 8
        "", // 9
        "general {", // 10
        "    # Turns the mod on or off. [default: true]", // 11
        "    B:enabled=true", // 12
        "", // 13
        "    # How many items fit in a stack.", // 14
        "    # Values above 64 need a restart. [range: 1 ~ 128, default: 64]", // 15
        "    I:stackSize=64", // 16
        "", // 17
        "    # [range: 0.0 ~ 1.0, default: 0.5]", // 18
        "    D:chance=0.25", // 19
        "", // 20
        "    S:\"name with spaces\"=Hello = World {", // 21
        "", // 22
        "    # Blocked dimensions. [default: [-1], [1]]", // 23
        "    I:blockedDims <", // 24
        "        -1", // 25
        "        1", // 26
        "        7", // 27
        "     >", // 28
        "", // 29
        "    client {", // 30
        "        B:showHud=false", // 31
        "    }", // 32
        "", // 33
        "}", // 34
        "");

    @Test
    void parsesCategoriesAndTheirComments() throws ConfigParseException {
        List<ConfigCategory> roots = ForgeConfigParser.parse(FORGE_FILE);

        assertEquals(1, roots.size());
        ConfigCategory general = roots.get(0);
        assertEquals("general", general.getName());
        // The file header and the repeated category name are not part of the category comment.
        assertEquals("Main settings of the mod.", general.getComment());
        assertEquals(
            5,
            general.getProperties()
                .size());

        assertEquals(
            1,
            general.getChildren()
                .size());
        ConfigCategory client = general.getChildren()
            .get(0);
        assertEquals("client", client.getName());
        assertEquals("", client.getComment());
        assertEquals(
            "showHud",
            client.getProperties()
                .get(0)
                .getName());
    }

    @Test
    void parsesBooleanWithDefault() throws ConfigParseException {
        ConfigProperty enabled = property(0);

        assertEquals("enabled", enabled.getName());
        assertEquals(PropertyType.BOOLEAN, enabled.getType());
        assertFalse(enabled.isList());
        assertEquals("true", enabled.getValue());
        assertEquals("true", enabled.getDefaultValue());
        assertNull(enabled.getMin());
        assertEquals(12, enabled.getStartLine());
        assertEquals(12, enabled.getEndLine());
    }

    @Test
    void parsesRangeFromMultiLineComment() throws ConfigParseException {
        ConfigProperty stackSize = property(1);

        assertEquals(PropertyType.INTEGER, stackSize.getType());
        assertEquals("64", stackSize.getValue());
        assertEquals(
            "How many items fit in a stack.\nValues above 64 need a restart. [range: 1 ~ 128, default: 64]",
            stackSize.getComment());
        assertEquals(1.0, stackSize.getMin());
        assertEquals(128.0, stackSize.getMax());
        assertEquals("64", stackSize.getDefaultValue());
    }

    @Test
    void parsesDouble() throws ConfigParseException {
        ConfigProperty chance = property(2);

        assertEquals(PropertyType.DOUBLE, chance.getType());
        assertEquals("0.25", chance.getValue());
        assertEquals(0.0, chance.getMin());
        assertEquals(1.0, chance.getMax());
        assertEquals("0.5", chance.getDefaultValue());
    }

    @Test
    void quotedNameAndValueWithSpecialCharacters() throws ConfigParseException {
        ConfigProperty text = property(3);

        assertEquals("name with spaces", text.getName());
        assertEquals(PropertyType.STRING, text.getType());
        // '=' and '{' inside the value must not be read as syntax.
        assertEquals("Hello = World {", text.getValue());
        assertEquals("", text.getComment());
        assertNull(text.getDefaultValue());
    }

    @Test
    void parsesListWithLineRange() throws ConfigParseException {
        ConfigProperty dims = property(4);

        assertTrue(dims.isList());
        assertNull(dims.getValue());
        assertEquals(Arrays.asList("-1", "1", "7"), dims.getListValues());
        assertEquals("[-1], [1]", dims.getDefaultValue());
        assertEquals(24, dims.getStartLine());
        assertEquals(28, dims.getEndLine());
    }

    @Test
    void ignoresByteOrderMark() throws ConfigParseException {
        List<ConfigCategory> roots = ForgeConfigParser.parse(Arrays.asList("\uFEFFgeneral {", "    B:a=true", "}"));

        assertEquals(
            "general",
            roots.get(0)
                .getName());
    }

    @Test
    void emptyFileHasNoCategories() throws ConfigParseException {
        assertTrue(
            ForgeConfigParser.parse(Arrays.asList("# only a comment", ""))
                .isEmpty());
    }

    @Test
    void rejectsPlainKeyValueFile() {
        ConfigParseException e = assertThrows(
            ConfigParseException.class,
            () -> ForgeConfigParser.parse(Arrays.asList("# not a Forge file", "enabled=true")));

        assertEquals(1, e.getLine());
    }

    @Test
    void rejectsPropertyOutsideCategory() {
        assertThrows(ConfigParseException.class, () -> ForgeConfigParser.parse(Arrays.asList("B:enabled=true")));
    }

    @Test
    void rejectsUnknownType() {
        assertThrows(
            ConfigParseException.class,
            () -> ForgeConfigParser.parse(Arrays.asList("general {", "X:value=1", "}")));
    }

    @Test
    void rejectsUnclosedCategory() {
        assertThrows(
            ConfigParseException.class,
            () -> ForgeConfigParser.parse(Arrays.asList("general {", "    B:a=true")));
    }

    @Test
    void rejectsUnclosedList() {
        ConfigParseException e = assertThrows(
            ConfigParseException.class,
            () -> ForgeConfigParser.parse(Arrays.asList("general {", "    S:list <", "        a", "}")));

        assertEquals(1, e.getLine());
    }

    @Test
    void rejectsExtraClosingBrace() {
        assertThrows(ConfigParseException.class, () -> ForgeConfigParser.parse(Arrays.asList("}")));
    }

    private static ConfigProperty property(int index) throws ConfigParseException {
        return ForgeConfigParser.parse(FORGE_FILE)
            .get(0)
            .getProperties()
            .get(index);
    }
}
