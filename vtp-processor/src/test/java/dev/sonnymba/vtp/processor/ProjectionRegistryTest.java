package dev.sonnymba.vtp.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProjectionRegistryTest {

    private static ProjectionRegistry.Entry entry(String name, String key, boolean alias) {
        return new ProjectionRegistry.Entry(name, "com.acme." + name, "com.acme.Produit", List.of("nom", "prixVente"), key, alias);
    }

    @Test
    void registersOnceByName() {
        ProjectionRegistry registry = new ProjectionRegistry();

        assertThat(registry.register(entry("DTOProduitNomPrix_vente", "k1", false))).isInstanceOf(ProjectionRegistry.Outcome.Registered.class);
        assertThat(registry.register(entry("DTOProduitNomPrix_vente", "k1", false))).isInstanceOf(ProjectionRegistry.Outcome.AlreadyRegistered.class);
        assertThat(registry.entries()).hasSize(1);
    }

    @Test
    void detectsSameProjectionUnderAnotherName() {
        ProjectionRegistry registry = new ProjectionRegistry();
        registry.register(entry("ProduitCatalogue", "k1", true));

        var outcome = registry.register(entry("DTOProduitPrix_venteNom", "k1", false));

        assertThat(outcome).isInstanceOfSatisfying(ProjectionRegistry.Outcome.Duplicate.class,
                d -> assertThat(d.existing().name()).isEqualTo("ProduitCatalogue"));
    }

    @Test
    void writesIndex() {
        ProjectionRegistry registry = new ProjectionRegistry();
        registry.register(entry("ProduitCatalogue", "k1", true));

        assertThat(registry.toIndex()).contains("ProduitCatalogue=com.acme.ProduitCatalogue|com.acme.Produit|nom,prixVente|alias");
        assertThat(registry.find("ProduitCatalogue")).isPresent();
        assertThat(registry.contains("Other")).isFalse();
    }
}
