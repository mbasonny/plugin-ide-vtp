package dev.sonnymba.vtp.sample;

import static org.assertj.core.api.Assertions.assertThat;

import dev.sonnymba.vtp.sample.domain.Commande;
import dev.sonnymba.vtp.sample.domain.DTOLigneCommandeDesignationQuantitePrix_unitaire;
import dev.sonnymba.vtp.sample.domain.LigneCommande;
import dev.sonnymba.vtp.sample.domain.StatutCommande;
import dev.sonnymba.vtp.sample.service.CommandeService;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommandeServiceTest {

    private final CommandeService service = new CommandeService();

    private static LigneCommande ligne(String designation, int quantite, String prix) {
        LigneCommande l = new LigneCommande();
        l.setDesignation(designation);
        l.setQuantite(quantite);
        l.setPrixUnitaire(new BigDecimal(prix));
        return l;
    }

    @Test
    void compoundFieldsAreCamelCased() {
        Commande commande = new Commande();
        commande.setNumero("CMD-2026-0042");
        commande.setStatut(StatutCommande.VALIDEE);
        List<LigneCommande> lignes = List.of(ligne("Poivre blanc de Penja 250 g", 2, "4500"), ligne("Miel d'Oku 500 g", 1, "6000"));

        var recap = service.recapitulatif(commande, lignes);

        assertThat(recap.numero()).isEqualTo("CMD-2026-0042");
        assertThat(recap.montantTotal()).isEqualByComparingTo("15000");
        assertThat(recap.statut()).isEqualTo(StatutCommande.VALIDEE);
    }

    @Test
    void multiWordEntityUsesLongestPrefix() {
        var lignes = service.lignes(List.of(ligne("Café arabica de l'Ouest 1 kg", 3, "8000")));

        assertThat(lignes).containsExactly(
                new DTOLigneCommandeDesignationQuantitePrix_unitaire("Café arabica de l'Ouest 1 kg", 3, new BigDecimal("8000")));
    }

    @Test
    void primitiveFieldsAreAlwaysMerged() {
        LigneCommande target = ligne("Cacao", 10, "1000");

        new DTOLigneCommandeDesignationQuantitePrix_unitaire(null, 0, null).merge(target);

        assertThat(target.getQuantite()).isZero();
        assertThat(target.getDesignation()).isEqualTo("Cacao");
    }

    @Test
    void registryIndexListsEveryProjectionOnce() throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("META-INF/vtp/projections.idx")) {
            assertThat(in).isNotNull();
            List<String> lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> !l.startsWith("#")).toList();
            assertThat(lines).hasSize(6).doesNotHaveDuplicates();
            assertThat(lines).anyMatch(l -> l.startsWith("ClientResume=") && l.endsWith("|alias"));
        }
    }
}
