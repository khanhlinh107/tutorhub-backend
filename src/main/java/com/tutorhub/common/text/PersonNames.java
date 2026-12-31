package com.tutorhub.common.text;

import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;

/** Vietnamese class lists are sorted by given name, which is the last word of a full name. */
public final class PersonNames {

    private static final Collator VIETNAMESE = Collator.getInstance(Locale.of("vi"));

    public static final Comparator<String> BY_GIVEN_NAME =
            Comparator.comparing(PersonNames::givenName, VIETNAMESE::compare).thenComparing(VIETNAMESE::compare);

    private PersonNames() {
    }

    private static String givenName(String fullName) {
        return fullName.substring(fullName.lastIndexOf(' ') + 1);
    }
}
