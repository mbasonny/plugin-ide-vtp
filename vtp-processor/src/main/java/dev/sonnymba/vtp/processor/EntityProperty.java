package dev.sonnymba.vtp.processor;

import java.util.List;

/**
 * A property of a projectable entity, as seen by the processor.
 *
 * @param name           Java property name, e.g. {@code prixAchat}
 * @param type           fully qualified source type, e.g. {@code java.math.BigDecimal}
 * @param primitive      whether the type is a Java primitive
 * @param getter         public accessor name, or {@code null} when absent
 * @param setter         public mutator name, or {@code null} when absent
 * @param sensitive      blacklisted: can never be projected
 * @param readOnly       protected: never written by {@code toEntity()} / {@code merge()}
 * @param constraints    Bean Validation annotations copied onto the record component
 * @param association    whether the property points to another {@code @VtpEntity}
 * @param target         qualified name of the referenced entity (or element entity of a
 *                       collection), or of a navigable value type such as an embeddable;
 *                       {@code null} for JDK and primitive types
 * @param optionalGetter the getter returns {@code Optional<type>}: it is unwrapped
 */
public record EntityProperty(String name, String type, boolean primitive, String getter, String setter,
                             boolean sensitive, boolean readOnly, List<String> constraints,
                             Association association, String target, boolean optionalGetter) {

    /** How a property relates to other {@code @VtpEntity} types. */
    public enum Association {
        /** Plain value (scalar, enum, embeddable, JDK collection of values...). */
        NONE,
        /** To-one association: the type is a {@code @VtpEntity}. */
        ONE,
        /** To-many association: a {@code Collection} of a {@code @VtpEntity}. */
        MANY,
        /** Entity hidden in a {@code Map}, an array or an {@code Optional}: not projectable. */
        UNSUPPORTED
    }

    public EntityProperty {
        constraints = List.copyOf(constraints);
    }

    /** Plain value property. */
    public EntityProperty(String name, String type, boolean primitive, String getter, String setter,
                          boolean sensitive, boolean readOnly, List<String> constraints) {
        this(name, type, primitive, getter, setter, sensitive, readOnly, constraints, Association.NONE, null, false);
    }

    public boolean writable() {
        return setter != null && !readOnly && association == Association.NONE;
    }

    public boolean isAssociation() {
        return association != Association.NONE;
    }

    /** Java expression reading this property on {@code owner}, e.g. {@code source.getNom()}. */
    public String read(String owner) {
        return owner + "." + getter + "()" + (optionalGetter ? ".orElse(null)" : "");
    }
}
