package com.alpha6000.simpleteleport.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Command argument parsing and tab completion helpers. */
public final class Args {
    private Args() {
    }

    /**
     * Joins args from {@code start} and splits them again, keeping "quoted words" (or 'quoted')
     * together. Null when a quote is left open.
     */
    public static List<String> parse(String[] args, int start) {
        String input = String.join(" ", Arrays.copyOfRange(args, start, args.length));
        List<String> result = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        char quote = 0;
        boolean started = false;
        for (char c : input.toCharArray()) {
            if (quote != 0) {
                if (c == quote) quote = 0;
                else value.append(c);
            } else if (c == '"' || c == '\'') {
                quote = c;
                started = true;
            } else if (Character.isWhitespace(c)) {
                if (started) {
                    result.add(value.toString());
                    value.setLength(0);
                    started = false;
                }
            } else {
                started = true;
                value.append(c);
            }
        }
        if (quote != 0) return null;
        if (started) result.add(value.toString());
        return result;
    }

    /** Tab suggestions must be quoted when they contain spaces, to match {@link #parse}. */
    public static List<String> quoted(List<String> values) {
        return values.stream()
                .map(value -> value.chars().anyMatch(Character::isWhitespace) ? "\"" + value + "\"" : value)
                .collect(Collectors.toList());
    }

    public static String unquote(String raw) {
        List<String> parsed = parse(new String[]{raw}, 0);
        return parsed == null || parsed.isEmpty() ? raw : parsed.get(0);
    }

    /** The values starting with the token (case ignored), sorted. */
    public static List<String> matching(List<String> values, String token) {
        String lowerToken = token.toLowerCase(Locale.ROOT);
        return values.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lowerToken))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }
}
