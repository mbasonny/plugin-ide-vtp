package dev.sonnymba.vtp.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Local virtual alias, the Java equivalent of {@code using ShortDTO = DTOProduitPrix_achatNom;}.
 *
 * <p>The projection described by {@link #target()} is generated under the readable
 * {@link #name()} instead of its long canonical name. The compilation registry guarantees
 * that a given projection is generated only once: using both the alias and the canonical
 * name in the same build is reported as a duplicate.</p>
 *
 * <p>Associations to other {@code @VtpEntity} types are never copied raw: flatten them in the
 * name ({@code DTOCommandeNumeroClient__nom}) or nest a projection with {@link #nested()}.</p>
 */
@Documented
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
@Repeatable(VtpAliases.class)
public @interface VtpAlias {

    /** Simple name of the generated record, e.g. {@code ProduitCatalogue}. */
    String name();

    /** Canonical projection name, e.g. {@code DTOProduitNomPrix_vente}. */
    String target();

    /**
     * Nested projections of the associations listed in {@link #target()}, as
     * {@code "association=DTOName"}: a to-one association becomes a nested record, a
     * collection becomes a {@code List} of it, filled through {@code ofAll()}.
     *
     * <pre>{@code
     * @VtpAlias(name = "CommandeDetail", target = "DTOCommandeNumeroClientLignes",
     *           nested = {"client=DTOClientNomVille", "lignes=DTOLigneCommandeDesignationQuantite"})
     * }</pre>
     *
     * <p>Nested names must be canonical {@code DTO...} names (not aliases): nesting is one
     * level deep, which rules out cycles. Deeper data is reached by flattening inside the
     * nested name, e.g. {@code DTOLigneCommandeQuantiteProduit__nom}.</p>
     */
    String[] nested() default {};
}
