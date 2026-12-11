package io.github.ruyxx.confighub.config;

/**
 * Checks text typed for a setting the same way Forge will read it at the next start, so a typo cannot reach the file.
 */
public final class ValueCheck {

    private ValueCheck() {}

    /**
     * @param text one value, or one list entry for a list property
     * @return null if Forge accepts the value, otherwise a short reason to show the user
     */
    public static String problem(ConfigProperty property, String text) {
        String trimmed = text.trim();
        double number;
        switch (property.getType()) {
            case BOOLEAN:
                // Forge's Property.getBoolean() only knows these two words.
                return trimmed.equalsIgnoreCase("true") || trimmed.equalsIgnoreCase("false") ? null
                    : "Must be true or false";
            case INTEGER:
                try {
                    number = Integer.parseInt(trimmed);
                } catch (NumberFormatException e) {
                    return "Must be a whole number";
                }
                break;
            case DOUBLE:
                try {
                    number = Double.parseDouble(trimmed);
                } catch (NumberFormatException e) {
                    return "Must be a number";
                }
                break;
            default:
                return null;
        }
        if (property.getMin() != null && number < property.getMin()
            || property.getMax() != null && number > property.getMax()) {
            return "Must be between " + format(property.getMin()) + " and " + format(property.getMax());
        }
        return null;
    }

    /** 64.0 becomes "64"; 0.5 stays "0.5". */
    private static String format(Double value) {
        if (value == null) {
            return "?";
        }
        return value == Math.rint(value) && Math.abs(value) < 1e15 ? String.valueOf(value.longValue())
            : String.valueOf(value);
    }
}
