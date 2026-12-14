package com.ghaslago.service.handoff;

import com.ghaslago.web.ApiException;
import com.ghaslago.web.Dtos.TagCheck;

import java.util.*;

/** Check 1 of a handoff: do the scanned tags match exactly the expected tags? (Assignment 3, B3) */
public final class TagMatcher {

    private static final String TAG_PATTERN = "[A-Z0-9][A-Z0-9-]{3,19}";

    private TagMatcher() {
    }

    /** Trims and upper-cases tags and rejects bad formats and duplicates. */
    public static List<String> normalize(List<String> tags) {
        Set<String> result = new LinkedHashSet<>();
        for (String raw : tags) {
            String tag = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
            if (!tag.matches(TAG_PATTERN)) {
                throw ApiException.badRequest("BAD_TAG", "A bag tag has 4 to 20 letters, digits or dashes.");
            }
            if (!result.add(tag)) {
                throw ApiException.badRequest("DUPLICATE_TAG", "Tag " + tag + " was entered twice.");
            }
        }
        return List.copyOf(result);
    }

    public static TagCheck compare(Collection<String> expected, List<String> scanned) {
        List<String> matched = scanned.stream().filter(expected::contains).toList();
        List<String> unexpected = scanned.stream().filter(t -> !expected.contains(t)).toList();
        int missing = expected.size() - matched.size();
        return new TagCheck(matched, unexpected, missing, unexpected.isEmpty() && missing == 0);
    }

    /** Blocks the handoff on any mismatch; custody stays with whoever accepted the bags last. */
    public static void requireExactMatch(Collection<String> expected, List<String> scanned) {
        TagCheck check = compare(expected, scanned);
        if (!check.complete()) {
            String wrong = check.unexpected().isEmpty() ? "" : " Unknown tag(s): " + String.join(", ", check.unexpected()) + ".";
            throw ApiException.conflict("TAG_MISMATCH",
                    "Handoff blocked: " + check.missing() + " expected bag(s) not scanned." + wrong);
        }
    }
}
