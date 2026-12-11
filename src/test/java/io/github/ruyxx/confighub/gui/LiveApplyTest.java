package io.github.ruyxx.confighub.gui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Property;

import org.junit.jupiter.api.Test;

import cpw.mods.fml.client.config.IConfigElement;

class LiveApplyTest {

    private final ConfigCategory general = new ConfigCategory("general");
    private final ConfigCategory client = new ConfigCategory("client", general);
    private final Property preview = new Property("blockPreview", "256", Property.Type.INTEGER);
    private final Property nestedPreview = new Property("blockPreview", "8", Property.Type.INTEGER);
    private final Property dims = new Property("dims", new String[] { "-1", "1" }, Property.Type.INTEGER);

    LiveApplyTest() {
        general.put(preview.getName(), preview);
        general.put(dims.getName(), dims);
        client.put(nestedPreview.getName(), nestedPreview);
    }

    @Test
    void updatesTheLivePropertyInTheRightCategory() {
        int updated = LiveApply.updateProperties(
            categoryScreen(),
            Arrays.asList(
                change("general", "blockPreview", "256", "2"),
                new LiveApply.Change(
                    "general > client",
                    "blockPreview",
                    false,
                    Collections.singletonList("8"),
                    Collections.singletonList("4"))));

        assertEquals(2, updated);
        assertEquals("2", preview.getString());
        assertEquals("4", nestedPreview.getString());
    }

    @Test
    void updatesLists() {
        LiveApply.updateProperties(
            categoryScreen(),
            Collections.singletonList(
                new LiveApply.Change("general", "dims", true, Arrays.asList("-1", "1"), Arrays.asList("7"))));

        assertArrayEquals(new String[] { "7" }, dims.getStringList());
    }

    @Test
    void findsPropertiesListedWithoutTheirCategory() {
        // Many mods put the properties of "general" straight on the screen.
        List<IConfigElement> flat = new ConfigElement(general).getChildElements();
        flat.removeIf(element -> !element.isProperty());

        assertEquals(
            1,
            LiveApply.updateProperties(flat, Collections.singletonList(change("general", "blockPreview", "256", "2"))));
        assertEquals("2", preview.getString());
    }

    @Test
    void leavesAPropertyWithAnotherValueAlone() {
        // Same name, but the value in memory is not what the file held: it belongs to some other file.
        int updated = LiveApply.updateProperties(
            categoryScreen(),
            Collections.singletonList(change("general", "blockPreview", "64", "2")));

        assertEquals(0, updated);
        assertEquals("256", preview.getString());
    }

    private List<IConfigElement> categoryScreen() {
        List<IConfigElement> elements = new ArrayList<>();
        elements.add(new ConfigElement(general));
        return elements;
    }

    private static LiveApply.Change change(String category, String name, String oldValue, String newValue) {
        return new LiveApply.Change(
            category,
            name,
            false,
            Collections.singletonList(oldValue),
            Collections.singletonList(newValue));
    }
}
