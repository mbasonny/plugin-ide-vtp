package dev.sonnymba.vtp.showcase.catalogue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import dev.sonnymba.vtp.showcase.catalogue.domain.Categorie;
import dev.sonnymba.vtp.showcase.catalogue.domain.DTOProduitDescriptionPrix_venteStock;
import dev.sonnymba.vtp.showcase.catalogue.domain.Produit;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitCreation;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CatalogueServiceTest {

    private static final Instant CREATED = Instant.parse("2026-09-01T12:00:00Z");
    private static final Instant NOW = Instant.parse("2026-11-29T10:00:00Z");

    @Mock
    private ProduitRepository repository;

    private CatalogueService service;

    @BeforeEach
    void setUp() {
        service = new CatalogueService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static Produit miel() {
        Produit p = new Produit();
        p.setId(3L);
        p.setReference("MIE-003");
        p.setNom("Miel blanc d'Oku");
        p.setDescription("500 g");
        p.setCategorie(Categorie.MIEL);
        p.setPrixAchat(new BigDecimal("4200"));
        p.setPrixVente(new BigDecimal("7500"));
        p.setStock(35);
        p.setMargeNegociee(new BigDecimal("3300"));
        p.setCreatedAt(CREATED);
        p.setUpdatedAt(CREATED);
        return p;
    }

    @Test
    void catalogueFiltersByCategory() {
        Produit autre = miel();
        autre.setId(4L);
        autre.setCategorie(Categorie.EPICES);
        given(repository.findAll()).willReturn(List.of(miel(), autre));

        assertThat(service.catalogue(Categorie.MIEL)).singleElement().satisfies(p -> assertThat(p.id()).isEqualTo(3L));
        assertThat(service.catalogue(null)).hasSize(2);
    }

    @Test
    void createUsesToEntityAndStampsDates() {
        given(repository.findByReference("ERA-010")).willReturn(Optional.empty());
        given(repository.save(any())).willAnswer(inv -> {
            Produit p = inv.getArgument(0);
            p.setId(10L);
            return p;
        });

        var created = service.creer(new ProduitCreation("ERA-010", "Tire d'érable", null, Categorie.ERABLE, "Québec",
                new BigDecimal("2000"), new BigDecimal("3500"), 20));

        assertThat(created.id()).isEqualTo(10L);
        assertThat(created.createdAt()).isEqualTo(NOW);
        assertThat(created.nom()).isEqualTo("Tire d'érable");
    }

    @Test
    void createRejectsDuplicateReference() {
        given(repository.findByReference("MIE-003")).willReturn(Optional.of(miel()));

        assertThatThrownBy(() -> service.creer(new ProduitCreation("MIE-003", "x", null, null, null, null, BigDecimal.ONE, 1)))
                .isInstanceOf(ReferenceDejaUtiliseeException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void updateMergesOnlyCarriedNonNullFields() {
        given(repository.findById(3L)).willReturn(Optional.of(miel()));
        given(repository.save(any())).willAnswer(inv -> inv.getArgument(0));

        var updated = service.mettreAJour(3L, new DTOProduitDescriptionPrix_venteStock(null, new BigDecimal("7900"), null));

        assertThat(updated.prixVente()).isEqualByComparingTo("7900");
        assertThat(updated.description()).isEqualTo("500 g");
        assertThat(updated.stock()).isEqualTo(35);
        assertThat(updated.id()).isEqualTo(3L);
        assertThat(updated.createdAt()).isEqualTo(CREATED);
        assertThat(updated.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void missingProductRaises() {
        given(repository.findById(42L)).willReturn(Optional.empty());
        given(repository.deleteById(42L)).willReturn(false);

        assertThatThrownBy(() -> service.detail(42L)).isInstanceOf(ProduitIntrouvableException.class);
        assertThatThrownBy(() -> service.supprimer(42L)).isInstanceOf(ProduitIntrouvableException.class);
    }

    @Test
    void sensitiveFieldsAreNotPartOfAnyProjection() {
        assertThat(dev.sonnymba.vtp.showcase.catalogue.domain.ProduitDetail.class.getRecordComponents())
                .extracting("name")
                .doesNotContain("margeNegociee", "motDePasseFournisseur");
    }
}
