package dev.sonnymba.vtp.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ProjectionNameTest {

    @Test
    void parsesSpecificationExample() {
        var parsed = ProjectionName.parse("DTOProduitPrix_achatNom", Set.of("Produit"));

        assertThat(parsed).isInstanceOfSatisfying(ProjectionName.Parsed.Ok.class, ok -> {
            assertThat(ok.entityName()).isEqualTo("Produit");
            assertThat(ok.segments()).containsExactly("Prix_achat", "Nom");
            assertThat(ok.properties()).containsExactly("prixAchat", "nom");
        });
    }

    @Test
    void longestEntityPrefixWins() {
        var parsed = ProjectionName.parse("DTOLigneCommandeQuantite", Set.of("Ligne", "LigneCommande", "Commande"));

        assertThat(parsed).isInstanceOfSatisfying(ProjectionName.Parsed.Ok.class,
                ok -> assertThat(ok.entityName()).isEqualTo("LigneCommande"));
    }

    @Test
    void entityPrefixMustEndOnASegmentBoundary() {
        assertThat(ProjectionName.parse("DTOProduitsNom", Set.of("Produit")))
                .isInstanceOf(ProjectionName.Parsed.UnknownEntity.class);
    }

    @Test
    void reportsMissingFields() {
        assertThat(ProjectionName.parse("DTOProduit", Set.of("Produit")))
                .isEqualTo(new ProjectionName.Parsed.NoFields("DTOProduit", "Produit"));
    }

    @ParameterizedTest
    @CsvSource({"ProduitDTO", "DTOproduit", "Dto", "DTO", "DTO1x"})
    void rejectsNonCandidates(String name) {
        assertThat(ProjectionName.isCandidate(name)).isFalse();
        assertThat(ProjectionName.parse(name, Set.of("Produit"))).isInstanceOf(ProjectionName.Parsed.NotACandidate.class);
    }

    @ParameterizedTest
    @CsvSource({"Prix_achat,prixAchat", "Nom,nom", "Date_de_livraison,dateDeLivraison", "Prix_Achat,prixAchat", "Adresse2,adresse2"})
    void segmentToProperty(String segment, String property) {
        assertThat(ProjectionName.toPropertyName(segment)).isEqualTo(property);
    }

    @Test
    void underscoreKeepsUpperCaseInSameSegment() {
        assertThat(ProjectionName.segments("Prix_AchatNomStock")).containsExactly("Prix_Achat", "Nom", "Stock");
    }

    @Test
    void canonicalNameRoundTrips() {
        String name = ProjectionName.canonicalName("Produit", List.of("prixAchat", "nom"));

        assertThat(name).isEqualTo("DTOProduitPrix_achatNom");
        assertThat(((ProjectionName.Parsed.Ok) ProjectionName.parse(name, Set.of("Produit"))).properties())
                .containsExactly("prixAchat", "nom");
    }
}
