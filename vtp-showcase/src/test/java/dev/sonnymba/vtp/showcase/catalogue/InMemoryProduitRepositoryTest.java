package dev.sonnymba.vtp.showcase.catalogue;

import static org.assertj.core.api.Assertions.assertThat;

import dev.sonnymba.vtp.showcase.catalogue.domain.InMemoryProduitRepository;
import dev.sonnymba.vtp.showcase.catalogue.domain.Produit;
import org.junit.jupiter.api.Test;

class InMemoryProduitRepositoryTest {

    private final InMemoryProduitRepository repository = new InMemoryProduitRepository();

    private static Produit produit(String reference) {
        Produit p = new Produit();
        p.setReference(reference);
        p.setNom("Produit " + reference);
        return p;
    }

    @Test
    void saveAssignsSequentialIdsAndKeepsOrder() {
        repository.save(produit("AAA-001"));
        repository.save(produit("BBB-002"));

        assertThat(repository.findAll()).extracting(Produit::getId).containsExactly(1L, 2L);
        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void findByReferenceIgnoresCase() {
        repository.save(produit("CAF-002"));

        assertThat(repository.findByReference("caf-002")).isPresent();
        assertThat(repository.findByReference("XXX-000")).isEmpty();
    }

    @Test
    void updateKeepsIdAndDeleteRemoves() {
        Produit p = repository.save(produit("MIE-003"));
        p.setNom("Miel");
        repository.save(p);

        assertThat(repository.findById(p.getId())).get().extracting(Produit::getNom).isEqualTo("Miel");
        assertThat(repository.deleteById(p.getId())).isTrue();
        assertThat(repository.deleteById(p.getId())).isFalse();
        assertThat(repository.findById(p.getId())).isEmpty();
    }
}
