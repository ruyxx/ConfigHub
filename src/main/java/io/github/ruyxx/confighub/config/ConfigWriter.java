package io.github.ruyxx.confighub.config;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Writes {@link ConfigEdit}s into a .cfg file by replacing only the lines of the edited properties. Comments, blank
 * lines, ordering and everything the user wrote by hand stay exactly as they were.
 */
public final class ConfigWriter {

    private ConfigWriter() {}

    /**
     * Returns {@code lines} with the edits applied; {@code lines} itself is not changed.
     *
     * @param lines the text the edited properties were parsed from, so their line numbers are valid
     * @throws IllegalArgumentException if two edits touch the same property
     * @throws IllegalStateException    if a property's lines do not hold that property, i.e. the text is not the one
     *                                  the property was parsed from
     */
    public static List<String> apply(List<String> lines, Collection<ConfigEdit> edits) {
        List<ConfigEdit> sorted = new ArrayList<>(edits);
        // Bottom to top: a list that grows or shrinks shifts the lines below it, but never the lines above.
        sorted.sort(
            Comparator.comparingInt(
                (ConfigEdit edit) -> edit.getProperty()
                    .getStartLine())
                .reversed());

        List<String> result = new ArrayList<>(lines);
        int previousStart = Integer.MAX_VALUE;
        for (ConfigEdit edit : sorted) {
            ConfigProperty property = edit.getProperty();
            if (property.getEndLine() >= previousStart) {
                throw new IllegalArgumentException("Two edits for the same lines, e.g. " + property.getName());
            }
            previousStart = property.getStartLine();
            checkPropertyLine(result, property);

            String firstLine = result.get(property.getStartLine());
            if (!property.isList()) {
                result.set(property.getStartLine(), firstLine.substring(0, valueStart(firstLine)) + edit.getValue());
                continue;
            }
            // List entries keep the indentation of the existing first entry, or Forge's: 4 spaces past the name.
            String indent = property.getEndLine() > property.getStartLine() + 1
                ? leadingWhitespace(result.get(property.getStartLine() + 1))
                : leadingWhitespace(firstLine) + "    ";
            List<String> entries = new ArrayList<>();
            for (String value : edit.getValues()) {
                entries.add(indent + value);
            }
            List<String> oldEntries = result.subList(property.getStartLine() + 1, property.getEndLine());
            oldEntries.clear();
            oldEntries.addAll(entries);
        }
        return result;
    }

    /**
     * Applies the edits to the file on disk.
     *
     * <ol>
     * <li>Checks that the file still has exactly the content it was parsed from. A mod may have rewritten it since,
     * and the line numbers would then point at the wrong lines.</li>
     * <li>Copies the original to {@code backupRoot}/relative path, unless a backup is already there, so the backup
     * is always the file as it was before ConfigHub first changed it.</li>
     * <li>Writes a temporary file next to the target and moves it over the target, so a crash mid-write can never
     * leave a half-written config.</li>
     * </ol>
     *
     * The {@link ConfigFile} is outdated afterwards; read the file again before editing it further.
     *
     * @throws IOException if the file changed on disk or cannot be written; the file is then left untouched
     */
    public static void save(ConfigFile file, Collection<ConfigEdit> edits, Path backupRoot) throws IOException {
        byte[] onDisk = Files.readAllBytes(file.getPath());
        if (!Arrays.equals(onDisk, file.render(file.getLines()))) {
            throw new IOException(
                file.getRelativePath()
                    + " was changed on disk after ConfigHub loaded it (or mixes line endings). Reopen ConfigHub and try again.");
        }
        byte[] newContent = file.render(apply(file.getLines(), edits));

        Path backup = backupRoot.resolve(file.getRelativePath());
        if (!Files.exists(backup)) {
            Files.createDirectories(backup.getParent());
            Files.write(backup, onDisk);
        }

        Path temp = file.getPath()
            .resolveSibling(
                file.getPath()
                    .getFileName() + ".confighub-tmp");
        try {
            Files.write(temp, newContent);
            try {
                Files.move(temp, file.getPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file.getPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            // Gone after a successful move; removes a partial temporary file after a failure.
            Files.deleteIfExists(temp);
        }
    }

    /** Guards against writing into lines that hold something else than the property. */
    private static void checkPropertyLine(List<String> lines, ConfigProperty property) {
        int start = property.getStartLine();
        int end = property.getEndLine();
        String expectedPrefix = property.getType()
            .getId() + ":";
        if (start < 0 || end >= lines.size()
            || !lines.get(start)
                .trim()
                .startsWith(expectedPrefix)
            || !lines.get(start)
                .contains(property.getName())) {
            throw new IllegalStateException("Line " + (start + 1) + " does not hold property " + property.getName());
        }
    }

    /** Index right after the '=' that separates name and value, the same way the parser finds it. */
    private static int valueStart(String line) {
        // "I:" comes first, so the name starts two characters after the indentation.
        int nameStart = leadingWhitespace(line).length() + 2;
        int searchFrom = nameStart;
        if (line.length() > nameStart && line.charAt(nameStart) == '"') {
            // Skip a quoted name, which may itself contain '='.
            searchFrom = line.indexOf('"', nameStart + 1);
        }
        int equals = line.indexOf('=', searchFrom);
        if (searchFrom < 0 || equals < 0) {
            throw new IllegalStateException("No '=' in property line: " + line);
        }
        return equals + 1;
    }

    private static String leadingWhitespace(String line) {
        int i = 0;
        while (i < line.length() && Character.isWhitespace(line.charAt(i))) {
            i++;
        }
        return line.substring(0, i);
    }
}
