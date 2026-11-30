package dev.sonnymba.vtp.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a field as read-only for projections: it can be exposed by {@code of()} but is
 * never written by the generated {@code toEntity()} and {@code merge()} methods.
 * Technical identifiers ({@code id}, {@code version}) and creation metadata
 * ({@code createdAt}, {@code dateCreation}, {@code createdBy}) are protected automatically.
 *
 * <p>Retention is {@link RetentionPolicy#CLASS}: it survives in jars, nothing is needed at runtime.</p>
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.FIELD)
public @interface VtpProtected {
}
