package io.github.ruyxx.confighub.config;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * One parsed .cfg file from the config folder, with the exact text it was parsed from.
 *
 * <p>
 * The text is kept so that a save can change single lines and write everything else back unchanged, and so that it
 * can check the file was not changed by someone else in the meantime.
 */
public final class ConfigFile {

    private final Path path;
    private final String relativePath;
    private final List<ConfigCategory> categories;
    private final List<String> lines;
    /** "\r\n" or "\n", whichever the file used; Forge writes the operating system's line separator. */
    private final String lineSeparator;
    private final boolean endsWithLineSeparator;

    public ConfigFile(Path path, String relativePath, List<ConfigCategory> categories, List<String> lines,
        String lineSeparator, boolean endsWithLineSeparator) {
        this.path = path;
        this.relativePath = relativePath;
        this.categories = categories;
        this.lines = Collections.unmodifiableList(lines);
        this.lineSeparator = lineSeparator;
        this.endsWithLineSeparator = endsWithLineSeparator;
    }

    /**
     * Reads and parses a file.
     *
     * @throws IOException          if the file cannot be read or is not valid UTF-8, the encoding Forge uses
     * @throws ConfigParseException if the file is not in Forge's format
     */
    public static ConfigFile read(Path path, String relativePath) throws IOException, ConfigParseException {
        byte[] bytes = Files.readAllBytes(path);
        // A strict decoder fails on invalid bytes instead of replacing them, so a save can never corrupt them.
        String text = StandardCharsets.UTF_8.newDecoder()
            .decode(ByteBuffer.wrap(bytes))
            .toString();
        String lineSeparator = text.contains("\r\n") ? "\r\n" : "\n";
        List<String> lines = new ArrayList<>(Arrays.asList(text.split("\r\n|\n|\r", -1)));
        // split() leaves an empty last element when the text ends with a line separator.
        boolean endsWithLineSeparator = lines.size() > 1 && lines.get(lines.size() - 1)
            .isEmpty();
        if (endsWithLineSeparator) {
            lines.remove(lines.size() - 1);
        }
        return new ConfigFile(
            path,
            relativePath,
            ForgeConfigParser.parse(lines),
            lines,
            lineSeparator,
            endsWithLineSeparator);
    }

    /** Turns lines back into file content using this file's line separator. */
    byte[] render(List<String> newLines) {
        String text = String.join(lineSeparator, newLines) + (endsWithLineSeparator ? lineSeparator : "");
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** Absolute location on disk. */
    public Path getPath() {
        return path;
    }

    /** Path inside the config folder with '/' separators, e.g. "GregTech/GregTech.cfg". */
    public String getRelativePath() {
        return relativePath;
    }

    public List<ConfigCategory> getCategories() {
        return categories;
    }

    /** The file's text, one entry per line, as it was when parsed. */
    public List<String> getLines() {
        return lines;
    }
}
