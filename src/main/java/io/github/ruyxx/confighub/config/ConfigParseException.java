package io.github.ruyxx.confighub.config;

/**
 * Thrown when a file is not a valid Forge config. Many mods keep files in other formats in config/, so callers are
 * expected to catch this and skip the file.
 */
public class ConfigParseException extends Exception {

    private final int line;

    /** @param line zero-based line number where parsing failed */
    public ConfigParseException(int line, String message) {
        super("Line " + (line + 1) + ": " + message);
        this.line = line;
    }

    /** Zero-based line number where parsing failed. */
    public int getLine() {
        return line;
    }
}
