package io.github.ruyxx.confighub.gui;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Property;

import cpw.mods.fml.client.FMLClientHandler;
import cpw.mods.fml.client.IModGuiFactory;
import cpw.mods.fml.client.config.GuiConfig;
import cpw.mods.fml.client.config.IConfigElement;
import cpw.mods.fml.client.event.ConfigChangedEvent;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.eventhandler.Event;
import io.github.ruyxx.confighub.ConfigHub;

/**
 * Applies saved changes to a running mod, for mods that have a config screen in Forge's mod list.
 *
 * <p>
 * A mod reads its config once at startup and keeps the values in memory, so writing the file alone changes nothing
 * until a restart. Forge's own config screen avoids that: it changes the mod's {@link Property} objects in memory,
 * then posts {@link ConfigChangedEvent.OnConfigChangedEvent}, which the mod handles by copying the values into its
 * fields. This class does the same after ConfigHub has written the file.
 */
final class LiveApply {

    /**
     * {@link ConfigElement} keeps the mod's live Property private. Forge classes are not obfuscated, so the name holds.
     */
    private static final Field PROPERTY_FIELD = findPropertyField();

    private LiveApply() {}

    /** One saved change, as {@link #apply} needs it. */
    static final class Change {

        final String categoryPath;
        final String name;
        final boolean list;
        final List<String> oldValues;
        final List<String> newValues;

        /** @param categoryPath nested category names joined with " > ", as {@code SettingIndex} builds them */
        Change(String categoryPath, String name, boolean list, List<String> oldValues, List<String> newValues) {
            this.categoryPath = categoryPath;
            this.name = name;
            this.list = list;
            this.oldValues = oldValues;
            this.newValues = newValues;
        }
    }

    /**
     * Applies the changes made to one mod's files.
     *
     * shortcut: finds the mod by the group's display name; files grouped under a guessed name get no live apply,
     * which is fine until a user reports a mod that should have matched.
     *
     * @return the names of the mods that were told about the changes
     */
    static List<String> apply(String groupName, List<Change> changes, GuiScreen parent) {
        List<String> applied = new ArrayList<>();
        for (ModContainer mod : Loader.instance()
            .getModList()) {
            if (!mod.getName()
                .equalsIgnoreCase(groupName)
                && !mod.getModId()
                    .equalsIgnoreCase(groupName)) {
                continue;
            }
            try {
                if (applyToMod(mod, changes, parent)) {
                    applied.add(mod.getName());
                }
            } catch (Exception | LinkageError e) {
                // The file is already saved; a mod that cannot be updated live simply needs a restart.
                ConfigHub.LOG.warn("Could not apply changes to {} without a restart", mod.getModId(), e);
            }
        }
        return applied;
    }

    private static boolean applyToMod(ModContainer mod, List<Change> changes, GuiScreen parent) throws Exception {
        IModGuiFactory factory = FMLClientHandler.instance()
            .getGuiFactoryFor(mod);
        if (factory == null || factory.mainConfigGuiClass() == null) {
            // No config screen in the mod list: the mod does not expect its config to change while running.
            return false;
        }
        // The same call Forge's mod list makes when you press "Config"; the screen is never shown.
        GuiScreen screen = factory.mainConfigGuiClass()
            .getConstructor(GuiScreen.class)
            .newInstance(parent);
        String configId = null;
        if (screen instanceof GuiConfig) {
            GuiConfig gui = (GuiConfig) screen;
            if (updateProperties(gui.configElements, changes) == 0) {
                // The changed file is not the config behind this screen; the event would reload old values.
                return false;
            }
            configId = gui.configID;
        }
        // A custom screen (not GuiConfig) means the mod reloads its config itself when it gets the event.
        boolean worldRunning = Minecraft.getMinecraft().theWorld != null;
        ConfigChangedEvent event = new ConfigChangedEvent.OnConfigChangedEvent(
            mod.getModId(),
            configId,
            worldRunning,
            false);
        FMLCommonHandler.instance()
            .bus()
            .post(event);
        if (event.getResult() != Event.Result.DENY) {
            FMLCommonHandler.instance()
                .bus()
                .post(new ConfigChangedEvent.PostConfigChangedEvent(mod.getModId(), configId, worldRunning, false));
        }
        return true;
    }

    /**
     * Writes the changes into the mod's live {@link Property} objects that a config screen's elements point to.
     *
     * @return how many changes found their property
     */
    static int updateProperties(List<IConfigElement> elements, List<Change> changes) {
        List<Found> found = new ArrayList<>();
        collect(elements, null, found);
        int updated = 0;
        for (Change change : changes) {
            Property property = find(found, change);
            if (property == null) {
                continue;
            }
            if (change.list) {
                property.set(change.newValues.toArray(new String[0]));
            } else {
                property.set(change.newValues.get(0));
            }
            updated++;
        }
        return updated;
    }

    /** A live property and the qualified name ("a.b") of the category it was listed under, or null if not known. */
    private static final class Found {

        final String category;
        final Property property;

        Found(String category, Property property) {
            this.category = category;
            this.property = property;
        }
    }

    private static void collect(List<IConfigElement> elements, String category, List<Found> found) {
        if (elements == null) {
            return;
        }
        for (IConfigElement element : elements) {
            if (element.isProperty()) {
                Property property = propertyOf(element);
                if (property != null) {
                    found.add(new Found(category, property));
                }
            } else {
                // Only Forge's ConfigElement names a real category; custom groupings keep the parent's name.
                String name = element instanceof ConfigElement ? element.getQualifiedName() : category;
                collect(element.getChildElements(), name, found);
            }
        }
    }

    /**
     * Picks the live property for a change: the one in the same category, or, for screens that list properties
     * without their category, the only one with that name. It must still hold the old (or already the new) value, so
     * a property of the same name from another file is never changed.
     */
    private static Property find(List<Found> found, Change change) {
        String category = change.categoryPath.replace(" > ", ".");
        Map<Property, Boolean> exact = new IdentityHashMap<>();
        Map<Property, Boolean> uncategorized = new IdentityHashMap<>();
        for (Found candidate : found) {
            if (!candidate.property.getName()
                .equals(change.name) || candidate.property.isList() != change.list) {
                continue;
            }
            if (category.equals(candidate.category)) {
                exact.put(candidate.property, true);
            } else if (candidate.category == null) {
                uncategorized.put(candidate.property, true);
            }
        }
        Map<Property, Boolean> pick = exact.isEmpty() ? uncategorized : exact;
        if (pick.size() != 1) {
            return null;
        }
        Property property = pick.keySet()
            .iterator()
            .next();
        List<String> current = property.isList() ? Arrays.asList(property.getStringList())
            : Collections.singletonList(property.getString());
        return current.equals(change.oldValues) || current.equals(change.newValues) ? property : null;
    }

    private static Property propertyOf(IConfigElement element) {
        if (PROPERTY_FIELD == null || !(element instanceof ConfigElement)) {
            return null;
        }
        try {
            return (Property) PROPERTY_FIELD.get(element);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static Field findPropertyField() {
        try {
            Field field = ConfigElement.class.getDeclaredField("prop");
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ConfigHub.LOG.warn("Forge's ConfigElement has no 'prop' field; mods using GuiConfig need a restart", e);
            return null;
        }
    }
}
