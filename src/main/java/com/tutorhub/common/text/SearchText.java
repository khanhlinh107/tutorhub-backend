package com.tutorhub.common.text;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/** Accent-insensitive search: "nguyen" finds "Nguyễn". Values are stored normalized next to the original. */
public final class SearchText {

    /** Escape character of {@link #containsPattern}. */
    public static final char ESCAPE = '\\';

    private SearchText() {
    }

    public static String normalize(String text) {
        return Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").strip().replaceAll("\\s+", " ");
    }

    /** Joins the non-null parts of a record into one searchable value. */
    public static String of(String... parts) {
        return Arrays.stream(parts).filter(Objects::nonNull).map(SearchText::normalize)
                .collect(Collectors.joining(" "));
    }

    /** LIKE pattern in which user input never acts as a wildcard. */
    public static String containsPattern(String query) {
        return "%" + escape(normalize(query)) + "%";
    }

    /** LIKE pattern for a value from {@link #of} whose first part starts with these whole words. */
    public static String firstWordsPattern(String words) {
        return escape(normalize(words)) + " %";
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
