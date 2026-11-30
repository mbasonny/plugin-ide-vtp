package dev.sonnymba.vtp.sample;

import static org.assertj.core.api.Assertions.assertThat;

import dev.sonnymba.vtp.sample.domain.Client;
import dev.sonnymba.vtp.sample.domain.Commande;
import dev.sonnymba.vtp.sample.domain.CommandeDetail;
import dev.sonnymba.vtp.sample.domain.DTOClientNomVille;
import dev.sonnymba.vtp.sample.domain.DTOCommandeNumeroClient__nomClient__villeMontant_total;
import dev.sonnymba.vtp.sample.domain.DTOLigneCommandeDesignationQuantitePrix_unitaire;
import dev.sonnymba.vtp.sample.domain.LigneCommande;
import dev.sonnymba.vtp.sample.domain.StatutCommande;
import dev.sonnymba.vtp.sample.service.CommandeService;
import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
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
        commande.setLignes(List.of(ligne("Poivre blanc de Penja 250 g", 2, "4500"), ligne("Miel d'Oku 500 g", 1, "6000")));

        var recap = service.recapitulatif(commande);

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
            assertThat(lines).hasSize(9).doesNotHaveDuplicates();
            assertThat(lines).anyMatch(l -> l.startsWith("ClientResume=") && l.endsWith("|alias"));
        }
    }

    private static Commande commande(String numero, Client client, LigneCommande... lignes) {
        Commande commande = new Commande();
        commande.setNumero(numero);
        commande.setClient(client);
        commande.setLignes(List.of(lignes));
        commande.setMontantTotal(new BigDecimal("9000"));
        return commande;
    }

    @Test
    @DisplayName("Client__nom flattens the to-one association, null-safe")
    void flattenedClient() {
        Client client = new Client(1L, "Ngono", "Aïcha", "aicha.ngono@example.cm", "+237 600 000 101", "Douala");

        var liste = service.liste(List.of(commande("CMD-1", client), commande("CMD-2", null)));

        assertThat(liste).containsExactly(
                new DTOCommandeNumeroClient__nomClient__villeMontant_total("CMD-1", "Ngono", "Douala", new BigDecimal("9000")),
                new DTOCommandeNumeroClient__nomClient__villeMontant_total("CMD-2", null, null, new BigDecimal("9000")));
    }

    @Test
    @DisplayName("nested: the client becomes a record, the lines a List of records; nothing else leaks")
    void nestedDetail() {
        Client client = new Client(1L, "Tremblay", "Luc", "luc.tremblay@example.ca", "+1 514 555 0102", "Montréal");
        client.setMotDePasse("jamais-expose");

        CommandeDetail detail = service.detail(commande("CMD-3", client, ligne("Café arabica 1 kg", 3, "8000")));

        assertThat(detail).isEqualTo(new CommandeDetail("CMD-3", StatutCommande.BROUILLON,
                new DTOClientNomVille("Tremblay", "Montréal"),
                List.of(new DTOLigneCommandeDesignationQuantitePrix_unitaire("Café arabica 1 kg", 3, new BigDecimal("8000")))));
        assertThat(detail.toString()).doesNotContain("jamais-expose").doesNotContain("@");
        assertThat(CommandeDetail.class.getRecordComponents()).extracting(RecordComponent::getType)
                .containsExactly(String.class, StatutCommande.class, DTOClientNomVille.class, List.class);
    }

    @Test
    @DisplayName("merge() of a nested projection never touches the associations")
    void nestedMergeKeepsAssociations() {
        Client client = new Client(1L, "Ngono", "Aïcha", "a@example.cm", "1", "Douala");
        Commande existing = commande("CMD-4", client);

        new CommandeDetail("CMD-4b", StatutCommande.PAYEE, new DTOClientNomVille("Pirate", "Nulle part"), List.of()).merge(existing);

        assertThat(existing.getNumero()).isEqualTo("CMD-4b");
        assertThat(existing.getStatut()).isEqualTo(StatutCommande.PAYEE);
        assertThat(existing.getClient()).isSameAs(client);
        assertThat(client.getNom()).isEqualTo("Ngono");
    }
}
