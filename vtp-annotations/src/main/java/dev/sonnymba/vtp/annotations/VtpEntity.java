package dev.sonnymba.vtp.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a mutable domain class as a source of Virtual Type Projections.
 *
 * <p>Any identifier of the form {@code DTO<Entity><Field1><Field2>...} found in the
 * compilation unit (method signature, local variable, generic argument, static call...)
 * makes the VTP processor generate the matching immutable {@code record} in the
 * entity's package, exactly once.</p>
 *
 * <pre>{@code
 * @VtpEntity
 * public class Produit { private Long id; private String nom; private BigDecimal prixAchat; ... }
 *
 * DTOProduitNomPrix_achat lire(Long id) { return DTOProduitNomPrix_achat.of(repo.get(id)); }
 * }</pre>
 *
 * <p>Retention is {@link RetentionPolicy#CLASS}: the marker is kept in the entity's class file
 * so that a module compiled against a jar of entities still recognises them (associations,
 * {@code -Avtp.entityPackages}), but the JVM never loads it: there is no runtime dependency.</p>
 */
@Documented
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface VtpEntity {
}
