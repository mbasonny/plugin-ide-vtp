package dev.sonnymba.vtp.processor;

import java.util.List;

/**
 * A property of a projectable entity, as seen by the processor.
 *
 * @param name        Java property name, e.g. {@code prixAchat}
 * @param type        fully qualified source type, e.g. {@code java.math.BigDecimal}
 * @param primitive   whether the type is a Java primitive
 * @param getter      public accessor name, or {@code null} when absent
 * @param setter      public mutator name, or {@code null} when absent
 * @param sensitive   blacklisted: can never be projected
 * @param readOnly    protected: never written by {@code toEntity()} / {@code merge()}
 * @param constraints Bean Validation annotations copied onto the record component
 */
public record EntityProperty(String name, String type, boolean primitive, String getter, String setter,
                             boolean sensitive, boolean readOnly, List<String> constraints) {

    public EntityProperty {
        constraints = List.copyOf(constraints);
    }

    public boolean writable() {
        return setter != null && !readOnly;
    }
}
