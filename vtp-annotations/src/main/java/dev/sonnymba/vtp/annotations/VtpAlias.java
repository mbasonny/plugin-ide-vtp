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
}
