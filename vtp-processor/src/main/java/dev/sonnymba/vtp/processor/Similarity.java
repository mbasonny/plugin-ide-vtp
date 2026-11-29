package dev.sonnymba.vtp.processor;

import java.util.Collection;
import java.util.Locale;
import java.util.Optional;

/** Small "did you mean ...?" helper based on the Levenshtein distance. */
public final class Similarity {

    private Similarity() {
    }

    public static int distance(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT);
        String y = b.toLowerCase(Locale.ROOT);
        int[] prev = new int[y.length() + 1];
        int[] curr = new int[y.length() + 1];
        for (int j = 0; j <= y.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= x.length(); i++) {
            curr[0] = i;
            for (int j = 1; j <= y.length(); j++) {
                int cost = x.charAt(i - 1) == y.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] tmp = prev;
            prev = curr;
            curr = tmp;
        }
        return prev[y.length()];
    }

    /** Closest candidate within a distance proportional to the word length, if any. */
    public static Optional<String> closest(String word, Collection<String> candidates) {
        String best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (String candidate : candidates) {
            int d = distance(word, candidate);
            if (d < bestDistance) {
                bestDistance = d;
                best = candidate;
            }
        }
        int threshold = Math.max(2, word.length() / 3);
        return bestDistance <= threshold ? Optional.ofNullable(best) : Optional.empty();
    }
}
