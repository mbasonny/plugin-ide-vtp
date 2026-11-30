package dev.sonnymba.vtp.processor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Introspected view of an {@code @VtpEntity} class (or of a navigable value type).
 *
 * @param simpleName       e.g. {@code Produit}
 * @param packageName      e.g. {@code com.acme.catalogue}
 * @param properties       properties in declaration order (super-classes first)
 * @param instantiable     has a public no-argument constructor (required by {@code toEntity()})
 * @param mutable          not a Java record: {@code merge()} is generated
 */
public record EntityModel(String simpleName, String packageName, List<EntityProperty> properties, boolean instantiable,
                          boolean mutable) {

    public EntityModel {
        properties = List.copyOf(properties);
    }

    public EntityModel(String simpleName, String packageName, List<EntityProperty> properties, boolean instantiable) {
        this(simpleName, packageName, properties, instantiable, true);
    }

    public String qualifiedName() {
        return packageName.isEmpty() ? simpleName : packageName + "." + simpleName;
    }

    public Optional<EntityProperty> property(String name) {
        return properties.stream().filter(p -> p.name().equals(name)).findFirst();
    }

    public Map<String, EntityProperty> byName() {
        Map<String, EntityProperty> map = new LinkedHashMap<>();
        properties.forEach(p -> map.put(p.name(), p));
        return map;
    }
}
