package io.github.ruyxx.confighub.config;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the text format of Forge 1.7.10's {@code net.minecraftforge.common.config.Configuration}:
 *
 * <pre>
 * # Comment for the property below [range: 0 ~ 100, default: 5]
 * general {
 *     I:count=5
 *     S:names &lt;
 *         first
 *         second
 *      &gt;
 *     nested { ... }
 * }
 * </pre>
 *
 * The parser does not use Forge's own class on purpose: Forge's loader drops comments it did not write itself and
 * needs a running game. This one is plain Java, so it can be unit tested, and it records line numbers so that a
 * writer can later change single values without touching the rest of the file.
 */
public final class ForgeConfigParser {

    /** What Forge appends to a comment for numbers: "[range: 0 ~ 100, default: 5]". Must be on the last line. */
    private static final Pattern RANGE_AND_DEFAULT = Pattern.compile("\\[range: (\\S+) ~ (\\S+), default: (.*)]\\s*$");
    /** What Forge appends to other comments: "[default: true]". Must be on the last line. */
    private static final Pattern DEFAULT_ONLY = Pattern.compile("\\[default: (.*)]\\s*$");
    /** Forge surrounds a category comment with these lines: "#####...", then "# name", "#-----...-#", the comment. */
    private static final Pattern HASH_LINE = Pattern.compile("#{2,}");
    private static final Pattern DASH_LINE = Pattern.compile("#-+#");

    private ForgeConfigParser() {}

    /**
     * Parses the lines of a .cfg file into its top-level categories.
     *
     * @throws ConfigParseException if the text is not in Forge's format
     */
    public static List<ConfigCategory> parse(List<String> lines) throws ConfigParseException {
        List<ConfigCategory> roots = new ArrayList<>();
        Deque<ConfigCategory> openCategories = new ArrayDeque<>();
        // Comment lines read since the last category or property; they belong to whatever comes next.
        List<String> pendingComment = new ArrayList<>();
        boolean inCommentBlock = false;
        boolean commentFromBlock = false;

        // State while inside a list property, between "S:name <" and ">".
        List<String> listValues = null;
        String listName = null;
        PropertyType listType = null;
        String listComment = null;
        int listStart = -1;

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i)
                .trim();
            if (i == 0 && line.startsWith("﻿")) {
                // A UTF-8 byte order mark, added by some Windows editors.
                line = line.substring(1)
                    .trim();
            }

            if (listValues != null) {
                if (line.equals(">")) {
                    addProperty(openCategories, listName, listType, null, listValues, listComment, listStart, i);
                    listValues = null;
                } else {
                    listValues.add(line);
                }
                continue;
            }

            if (line.isEmpty()) {
                // A blank line detaches a comment from what follows, except after a category comment block, which
                // Forge always separates from its "name {" line with one blank line.
                if (!inCommentBlock && !commentFromBlock) {
                    pendingComment.clear();
                    commentFromBlock = false;
                }
                continue;
            }

            if (line.startsWith("#")) {
                if (HASH_LINE.matcher(line)
                    .matches()) {
                    // "#####..." opens and closes a category comment block.
                    if (inCommentBlock) {
                        inCommentBlock = false;
                        commentFromBlock = true;
                    } else {
                        pendingComment.clear();
                        commentFromBlock = false;
                        inCommentBlock = true;
                    }
                } else if (!DASH_LINE.matcher(line)
                    .matches()) {
                        pendingComment.add(stripCommentMarker(line));
                    }
                continue;
            }

            if (line.startsWith("~")) {
                // File-level metadata such as "~CONFIG_VERSION: 1.0".
                pendingComment.clear();
                commentFromBlock = false;
                continue;
            }

            if (line.equals("}")) {
                if (openCategories.isEmpty()) {
                    throw new ConfigParseException(i, "'}' without a matching category");
                }
                openCategories.pop();
                pendingComment.clear();
                commentFromBlock = false;
                continue;
            }

            if (isPropertyLine(line)) {
                if (openCategories.isEmpty()) {
                    throw new ConfigParseException(i, "Property outside of a category");
                }
                PropertyType type = PropertyType.fromId(line.charAt(0));
                if (type == null) {
                    throw new ConfigParseException(i, "Unknown property type '" + line.charAt(0) + "'");
                }

                String rest = line.substring(2);
                String name;
                String afterName;
                if (rest.startsWith("\"")) {
                    // Forge quotes names that contain spaces or special characters: S:"my name"=value
                    int closingQuote = rest.indexOf('"', 1);
                    if (closingQuote < 0) {
                        throw new ConfigParseException(i, "Unclosed quote in property name");
                    }
                    name = rest.substring(1, closingQuote);
                    afterName = rest.substring(closingQuote + 1);
                } else {
                    int equals = rest.indexOf('=');
                    if (equals >= 0) {
                        name = rest.substring(0, equals)
                            .trim();
                        afterName = rest.substring(equals);
                    } else if (rest.endsWith("<")) {
                        name = rest.substring(0, rest.length() - 1)
                            .trim();
                        afterName = "<";
                    } else {
                        throw new ConfigParseException(i, "Expected '=' or '<' after property name");
                    }
                }
                if (name.isEmpty()) {
                    throw new ConfigParseException(i, "Empty property name");
                }

                String comment = String.join("\n", pendingComment);
                pendingComment.clear();
                commentFromBlock = false;
                String trimmedAfterName = afterName.trim();
                if (trimmedAfterName.startsWith("=")) {
                    String value = afterName.substring(afterName.indexOf('=') + 1);
                    addProperty(openCategories, name, type, value, null, comment, i, i);
                } else if (trimmedAfterName.equals("<")) {
                    listValues = new ArrayList<>();
                    listName = name;
                    listType = type;
                    listComment = comment;
                    listStart = i;
                } else {
                    throw new ConfigParseException(i, "Expected '=' or '<' after property name");
                }
                continue;
            }

            if (line.endsWith("{")) {
                String name = unquote(
                    line.substring(0, line.length() - 1)
                        .trim());
                // Forge repeats the category name as the first line of the category's comment block.
                if (!pendingComment.isEmpty() && pendingComment.get(0)
                    .equals(name)) {
                    pendingComment.remove(0);
                }
                ConfigCategory category = new ConfigCategory(name, String.join("\n", pendingComment));
                pendingComment.clear();
                commentFromBlock = false;
                if (openCategories.isEmpty()) {
                    roots.add(category);
                } else {
                    openCategories.peek()
                        .getChildren()
                        .add(category);
                }
                openCategories.push(category);
                continue;
            }

            throw new ConfigParseException(i, "Unrecognized line: " + line);
        }

        if (listValues != null) {
            throw new ConfigParseException(listStart, "List '" + listName + "' is never closed with '>'");
        }
        if (!openCategories.isEmpty()) {
            throw new ConfigParseException(
                lines.size() - 1,
                "Category '" + openCategories.peek()
                    .getName() + "' is never closed with '}'");
        }
        return roots;
    }

    /** Property lines start with a type letter and a colon, e.g. "B:" or "S:". */
    private static boolean isPropertyLine(String line) {
        return line.length() >= 2 && Character.isLetter(line.charAt(0)) && line.charAt(1) == ':';
    }

    private static void addProperty(Deque<ConfigCategory> openCategories, String name, PropertyType type, String value,
        List<String> listValues, String comment, int startLine, int endLine) {
        String defaultValue = null;
        Double min = null;
        Double max = null;

        Matcher range = RANGE_AND_DEFAULT.matcher(comment);
        if (range.find()) {
            min = parseDoubleOrNull(range.group(1));
            max = parseDoubleOrNull(range.group(2));
            defaultValue = range.group(3);
        } else {
            Matcher onlyDefault = DEFAULT_ONLY.matcher(comment);
            if (onlyDefault.find()) {
                defaultValue = onlyDefault.group(1);
            }
        }

        openCategories.peek()
            .getProperties()
            .add(
                new ConfigProperty(name, type, value, listValues, comment, defaultValue, min, max, startLine, endLine));
    }

    /** "# text" becomes "text"; extra indentation after the first space is kept. */
    private static String stripCommentMarker(String line) {
        String text = line.substring(1);
        return text.startsWith(" ") ? text.substring(1) : text;
    }

    private static String unquote(String name) {
        if (name.length() >= 2 && name.startsWith("\"") && name.endsWith("\"")) {
            return name.substring(1, name.length() - 1);
        }
        return name;
    }

    private static Double parseDoubleOrNull(String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
