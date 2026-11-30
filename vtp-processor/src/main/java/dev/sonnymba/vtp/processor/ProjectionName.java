package dev.sonnymba.vtp.processor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Parser for the VTP naming convention {@code DTO[Entity][Field1][Field2]...}.
 *
 * <p>Each field segment starts with an upper-case letter. The underscore is the semantic
 * delimiter of compound attributes: {@code Prix_achat} targets the {@code prixAchat}
 * property, so {@code DTOProduitPrix_achatNom} targets {@code prixAchat} and {@code nom}
 * of entity {@code Produit}.</p>
 */
public final class ProjectionName {

    /** Prefix every virtual projection starts with. */
    public static final String PREFIX = "DTO";

    /** Separator of a navigation path through an association: {@code Client__nom}. */
    public static final String PATH = "__";

    /** Identifiers that may denote a virtual projection (Unicode letters allowed: {@code DTOClientPrénom}). */
    public static final Pattern CANDIDATE = Pattern.compile("DTO\\p{Lu}[\\p{L}\\p{N}_]*");

    private ProjectionName() {
    }

    /** Result of parsing a candidate identifier. */
    public sealed interface Parsed permits Parsed.Ok, Parsed.UnknownEntity, Parsed.NoFields, Parsed.NotACandidate {

        /** The name was split into an entity and its field segments. */
        record Ok(String typeName, String entityName, List<String> segments, List<String> properties) implements Parsed {
        }

        /** No known entity is a prefix of the name. */
        record UnknownEntity(String typeName, String remainder) implements Parsed {
        }

        /** The entity matched but no field follows it. */
        record NoFields(String typeName, String entityName) implements Parsed {
        }

        /** The identifier does not follow the {@code DTO...} convention. */
        record NotACandidate(String typeName) implements Parsed {
        }
    }

    /** Same result as matching {@link #CANDIDATE}, without a regular expression (called for many identifiers). */
    public static boolean isCandidate(String identifier) {
        if (identifier == null || identifier.length() <= PREFIX.length() || !identifier.startsWith(PREFIX)) {
            return false;
        }
        int first = identifier.codePointAt(PREFIX.length());
        if (Character.getType(first) != Character.UPPERCASE_LETTER) {
            return false;
        }
        for (int i = PREFIX.length() + Character.charCount(first); i < identifier.length(); ) {
            int c = identifier.codePointAt(i);
            if (c != '_' && !Character.isLetter(c) && !isNumber(c)) {
                return false;
            }
            i += Character.charCount(c);
        }
        return true;
    }

    /** {@code \p{N}}: decimal digits, letter numbers and other numbers. */
    private static boolean isNumber(int c) {
        int type = Character.getType(c);
        return type == Character.DECIMAL_DIGIT_NUMBER || type == Character.LETTER_NUMBER || type == Character.OTHER_NUMBER;
    }

    /**
     * Parses {@code typeName} against the known entity simple names. The longest matching
     * entity name wins, so {@code LigneCommande} is preferred to {@code Ligne}.
     */
    public static Parsed parse(String typeName, Collection<String> entityNames) {
        return parseOrdered(typeName, byParsingOrder(entityNames));
    }

    /** Entity names longest first (then alphabetically): the order in which {@link #parse} tries them. */
    static List<String> byParsingOrder(Collection<String> entityNames) {
        List<String> sorted = new ArrayList<>(entityNames);
        sorted.sort(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        return sorted;
    }

    /** {@link #parse} with entity names already in {@link #byParsingOrder} order. */
    static Parsed parseOrdered(String typeName, List<String> sorted) {
        if (!isCandidate(typeName)) {
            return new Parsed.NotACandidate(typeName);
        }
        String rest = typeName.substring(PREFIX.length());
        for (String entity : sorted) {
            if (!rest.startsWith(entity)) {
                continue;
            }
            String fields = rest.substring(entity.length());
            if (fields.isEmpty()) {
                return new Parsed.NoFields(typeName, entity);
            }
            if (!Character.isUpperCase(fields.charAt(0))) {
                continue; // "Produits..." must not match entity "Produit"
            }
            List<String> segments = segments(fields);
            List<String> properties = segments.stream().map(ProjectionName::toPropertyName).toList();
            return new Parsed.Ok(typeName, entity, segments, properties);
        }
        return new Parsed.UnknownEntity(typeName, rest);
    }

    /**
     * Splits {@code Prix_achatNomStock} into {@code [Prix_achat, Nom, Stock]}: a new segment
     * starts at each upper-case letter that does not follow an underscore.
     */
    public static List<String> segments(String fields) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < fields.length(); i++) {
            char c = fields.charAt(i);
            boolean afterUnderscore = i > 0 && fields.charAt(i - 1) == '_';
            if (Character.isUpperCase(c) && !afterUnderscore && !current.isEmpty()) {
                result.add(current.toString());
                current.setLength(0);
            }
            current.append(c);
        }
        if (!current.isEmpty()) {
            result.add(current.toString());
        }
        return result;
    }

    /**
     * Navigation path of a segment: {@code Client__adresse__ville} becomes
     * {@code [client, adresse, ville]}, {@code Prix_achat} becomes {@code [prixAchat]}.
     * Returns an empty list when a step is empty or starts/ends with an underscore
     * ({@code Client___nom}, {@code Client__}).
     */
    public static List<String> path(String segment) {
        List<String> steps = new ArrayList<>();
        for (String step : segment.split(PATH, -1)) {
            if (step.isEmpty() || step.startsWith("_") || step.endsWith("_")) {
                return List.of();
            }
            steps.add(toPropertyName(step));
        }
        return steps;
    }

    /** {@code Prix_achat} becomes {@code prixAchat}; {@code Nom} becomes {@code nom}. */
    public static String toPropertyName(String segment) {
        String[] parts = segment.split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.isEmpty()) {
                sb.append(Character.toLowerCase(part.charAt(0))).append(part.substring(1));
            } else {
                sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return sb.toString();
    }

    /** Inverse of {@link #toPropertyName(String)}: {@code prixAchat} becomes {@code Prix_achat}. */
    public static String toSegment(String property) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < property.length(); i++) {
            char c = property.charAt(i);
            if (i == 0) {
                sb.append(Character.toUpperCase(c));
            } else if (Character.isUpperCase(c)) {
                sb.append('_').append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Builds the canonical projection name for an entity and ordered properties. */
    public static String canonicalName(String entity, List<String> properties) {
        StringBuilder sb = new StringBuilder(PREFIX).append(entity);
        properties.forEach(p -> sb.append(toSegment(p)));
        return sb.toString();
    }

    static String normalize(String name) {
        return name.replace("_", "").toLowerCase(Locale.ROOT);
    }
}
