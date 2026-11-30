package dev.sonnymba.vtp.processor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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

    @Test
    void doubleUnderscoreIsANavigationPath() {
        var parsed = (ProjectionName.Parsed.Ok) ProjectionName.parse("DTOCommandeNumeroClient__nomClient__adresse__ville", Set.of("Commande"));

        assertThat(parsed.segments()).containsExactly("Numero", "Client__nom", "Client__adresse__ville");
        assertThat(parsed.properties()).containsExactly("numero", "clientNom", "clientAdresseVille");
        assertThat(ProjectionName.path("Client__adresse__ville")).containsExactly("client", "adresse", "ville");
        assertThat(ProjectionName.path("Client__date_naissance")).containsExactly("client", "dateNaissance");
        assertThat(ProjectionName.path("Prix_achat")).containsExactly("prixAchat");
    }

    @ParameterizedTest
    @CsvSource({"Client___nom", "Client__", "Client__nom_"})
    void malformedPathsAreEmpty(String segment) {
        assertThat(ProjectionName.path(segment)).isEmpty();
    }

    @Test
    void acceptsNonAsciiIdentifiers() {
        assertThat(ProjectionName.isCandidate("DTOÉlèvePrénomÂge")).isTrue();
        var parsed = (ProjectionName.Parsed.Ok) ProjectionName.parse("DTOÉlèvePrénomÂge", Set.of("Élève"));

        assertThat(parsed.properties()).containsExactly("prénom", "âge");
    }

    @Test
    @DisplayName("entity names that are prefixes of others: the longest wins, even if the shorter has a matching field")
    void entityPrefixAmbiguity() {
        var parsed = (ProjectionName.Parsed.Ok) ProjectionName.parse("DTOClientPremiumNom", Set.of("Client", "ClientPremium"));

        assertThat(parsed.entityName()).isEqualTo("ClientPremium");
        assertThat(parsed.properties()).containsExactly("nom");
    }

    @ParameterizedTest
    @ValueSource(strings = {"DTO", "DTOx", "DTO_Nom", "DTO1Nom", "DTOClient", "DTOClientNom", "DTOClient$Nom", "DTOClient-Nom",
            "DTOÉlève", "DTOǅx", "DTOClientⅣ", "DTOClient½", "DTOClient٣", "DTOClient𝐀", "DTO𝐀Nom", "xDTOClient", "dtoClient",
            "DTOClient Nom", "DTOClientNom_", "DTOClient__nom", "DTOClient\u0000"})
    @DisplayName("isCandidate() agrees with the CANDIDATE pattern, supplementary characters included")
    void isCandidateMatchesThePattern(String identifier) {
        assertThat(ProjectionName.isCandidate(identifier)).isEqualTo(ProjectionName.CANDIDATE.matcher(identifier).matches());
    }
}
