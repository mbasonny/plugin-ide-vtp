package dev.sonnymba.vtp.processor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Compile-time guardrails.
 *
 * <ul>
 *   <li><b>Blacklist</b>: a property whose name contains a sensitive word (as whole camel-case
 *   words: {@code motDePasse}, {@code apiKey}, {@code resetToken}...) can never be projected.</li>
 *   <li><b>Protected</b>: technical identifiers and creation metadata are never written by
 *   {@code toEntity()} or {@code merge()}.</li>
 * </ul>
 */
public final class SecurityPolicy {

    public static final Set<String> DEFAULT_BLACKLIST = Set.of(
            "password", "passwd", "motdepasse", "secret", "token", "apikey", "privatekey",
            "credential", "credentials", "cvv", "pin", "salt", "otp");

    public static final Set<String> DEFAULT_PROTECTED = Set.of(
            "id", "uuid", "version", "createdat", "createdon", "createdby", "creationdate",
            "datecreation", "datedecreation", "creele", "creepar");

    private final Set<String> blacklist;
    private final Set<String> protectedNames;

    public SecurityPolicy(Set<String> extraBlacklist, Set<String> extraProtected) {
        this.blacklist = merge(DEFAULT_BLACKLIST, extraBlacklist);
        this.protectedNames = merge(DEFAULT_PROTECTED, extraProtected);
    }

    public static SecurityPolicy defaults() {
        return new SecurityPolicy(Set.of(), Set.of());
    }

    /** Parses a comma separated processor option value. */
    public static Set<String> csv(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        Set<String> out = new LinkedHashSet<>();
        Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).forEach(out::add);
        return out;
    }

    public boolean isBlacklisted(String property) {
        List<String> words = words(property);
        for (int i = 0; i < words.size(); i++) {
            StringBuilder joined = new StringBuilder();
            for (int j = i; j < words.size(); j++) {
                joined.append(words.get(j));
                if (blacklist.contains(joined.toString())) {
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isProtected(String property) {
        return protectedNames.contains(ProjectionName.normalize(property));
    }

    /** {@code resetTokenExpiry} becomes {@code [reset, token, expiry]}. */
    static List<String> words(String property) {
        List<String> words = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (char c : property.toCharArray()) {
            if (c == '_') {
                flush(words, current);
            } else if (Character.isUpperCase(c)) {
                flush(words, current);
                current.append(Character.toLowerCase(c));
            } else {
                current.append(Character.toLowerCase(c));
            }
        }
        flush(words, current);
        return words;
    }

    private static void flush(List<String> words, StringBuilder current) {
        if (!current.isEmpty()) {
            words.add(current.toString());
            current.setLength(0);
        }
    }

    private static Set<String> merge(Set<String> defaults, Set<String> extra) {
        Set<String> out = new LinkedHashSet<>(defaults);
        extra.forEach(e -> out.add(ProjectionName.normalize(e)));
        return Set.copyOf(out);
    }

    public Set<String> blacklist() {
        return blacklist;
    }

    public Set<String> protectedNames() {
        return protectedNames;
    }
}
