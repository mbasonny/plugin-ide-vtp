package dev.sonnymba.vtp.processor;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Compilation-wide singleton registry: whatever the number of usages, each virtual
 * projection is generated (and compiled) once, and two names describing the same
 * projection are detected.
 */
public final class ProjectionRegistry {

    /** A generated projection. */
    public record Entry(String name, String qualifiedName, String entity, List<String> properties, String key, boolean alias) {

        public Entry {
            properties = List.copyOf(properties);
        }

        public String toIndexLine() {
            return name + "=" + qualifiedName + "|" + entity + "|" + String.join(",", properties) + "|" + (alias ? "alias" : "canonical");
        }
    }

    /** Result of a registration attempt. */
    public sealed interface Outcome permits Outcome.Registered, Outcome.AlreadyRegistered, Outcome.Duplicate {
        record Registered(Entry entry) implements Outcome {
        }

        record AlreadyRegistered(Entry entry) implements Outcome {
        }

        record Duplicate(Entry existing) implements Outcome {
        }
    }

    private final Map<String, Entry> byName = new LinkedHashMap<>();
    private final Map<String, Entry> byKey = new LinkedHashMap<>();

    public synchronized Outcome register(Entry candidate) {
        Entry sameName = byName.get(candidate.name());
        if (sameName != null) {
            return new Outcome.AlreadyRegistered(sameName);
        }
        Entry sameKey = byKey.get(candidate.key());
        if (sameKey != null) {
            return new Outcome.Duplicate(sameKey);
        }
        byName.put(candidate.name(), candidate);
        byKey.put(candidate.key(), candidate);
        return new Outcome.Registered(candidate);
    }

    public synchronized boolean contains(String name) {
        return byName.containsKey(name);
    }

    public synchronized Optional<Entry> find(String name) {
        return Optional.ofNullable(byName.get(name));
    }

    public synchronized Collection<Entry> entries() {
        return List.copyOf(byName.values());
    }

    /** Content of {@code META-INF/vtp/projections.idx}. */
    public synchronized String toIndex() {
        StringBuilder sb = new StringBuilder("# VTP compilation registry - one line per generated projection\n");
        byName.values().forEach(e -> sb.append(e.toIndexLine()).append('\n'));
        return sb.toString();
    }
}
