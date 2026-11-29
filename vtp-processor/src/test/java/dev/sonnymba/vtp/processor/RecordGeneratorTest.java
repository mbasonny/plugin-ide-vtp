package dev.sonnymba.vtp.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecordGeneratorTest {

    private static final EntityModel PRODUIT = new EntityModel("Produit", "com.acme", List.of(
            new EntityProperty("id", "java.lang.Long", false, "getId", "setId", false, true, List.of()),
            new EntityProperty("nom", "java.lang.String", false, "getNom", "setNom", false, false,
                    List.of("@jakarta.validation.constraints.NotBlank")),
            new EntityProperty("stock", "int", true, "getStock", "setStock", false, false, List.of()),
            new EntityProperty("prixAchat", "java.math.BigDecimal", false, "getPrixAchat", null, false, false, List.of())),
            true);

    private static String generate(String name, boolean mergeNulls) {
        var parsed = (ProjectionName.Parsed.Ok) ProjectionName.parse(name, Set.of("Produit"));
        var resolution = ProjectionResolver.resolve(parsed, PRODUIT);
        assertThat(resolution.problems()).isEmpty();
        return RecordGenerator.generate(name, parsed, resolution, mergeNulls);
    }

    @Test
    void rendersRecordWithTransferMethods() {
        String source = generate("DTOProduitIdNomStockPrix_achat", false);

        assertThat(source)
                .contains("package com.acme;")
                .contains("public record DTOProduitIdNomStockPrix_achat(")
                .contains("@jakarta.validation.constraints.NotBlank String nom")
                .contains("java.math.BigDecimal prixAchat")
                .contains("public static DTOProduitIdNomStockPrix_achat of(Produit source)")
                .contains("public static java.util.List<DTOProduitIdNomStockPrix_achat> ofAll(")
                .contains("public Produit toEntity()")
                .contains("public Produit merge(Produit target)");
    }

    @Test
    void neverWritesProtectedOrReadOnlyFields() {
        String source = generate("DTOProduitIdNomStockPrix_achat", false);

        assertThat(source).doesNotContain("setId(").doesNotContain("setPrixAchat(")
                .contains("// sanitised, never merged: id, prixAchat");
    }

    @Test
    void mergeSkipsNullsUnlessConfigured() {
        assertThat(generate("DTOProduitNomStock", false))
                .contains("if (this.nom != null) {")
                .contains("        target.setStock(this.stock);");
        assertThat(generate("DTOProduitNomStock", true))
                .doesNotContain("if (this.nom != null)")
                .contains("target.setNom(this.nom);");
    }

    @Test
    void resolverReportsUnknownDuplicateAndSensitiveFields() {
        EntityModel withSecret = new EntityModel("Produit", "com.acme", List.of(
                new EntityProperty("nom", "java.lang.String", false, "getNom", "setNom", false, false, List.of()),
                new EntityProperty("codeSecret", "java.lang.String", false, "getCodeSecret", "setCodeSecret", true, false, List.of())),
                true);
        var parsed = (ProjectionName.Parsed.Ok) ProjectionName.parse("DTOProduitNommNomNomCode_secret", Set.of("Produit"));

        var problems = ProjectionResolver.resolve(parsed, withSecret).problems();

        assertThat(problems).hasSize(3);
        assertThat(problems.get(0)).contains("Unknown field 'Nomm'").contains("Did you mean 'Nom'");
        assertThat(problems.get(1)).contains("projected twice");
        assertThat(problems.get(2)).contains("blacklisted as sensitive");
    }
}
