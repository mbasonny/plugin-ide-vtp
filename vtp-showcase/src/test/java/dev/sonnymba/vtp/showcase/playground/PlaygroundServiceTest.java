package dev.sonnymba.vtp.showcase.playground;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.CompileRequest;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.Preset;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class PlaygroundServiceTest {

    private static final PlaygroundService service = new PlaygroundService(new PlaygroundProperties(20_000, 2, Duration.ofSeconds(20)));
    private final PresetCatalog presets = new PresetCatalog();

    @AfterAll
    static void shutdown() {
        service.destroy();
    }

    private PlaygroundDtos.CompileResponse run(String presetId) {
        Preset p = presets.find(presetId).orElseThrow();
        return service.compile(new CompileRequest(p.entity(), p.usage(), null, false));
    }

    @Test
    void specificationPresetGeneratesTwoRecords() {
        var response = run("specification");

        assertThat(response.success()).isTrue();
        assertThat(response.diagnostics()).noneMatch(d -> d.kind().equals("ERROR"));
        assertThat(response.generated()).extracting(PlaygroundDtos.GeneratedRecord::name)
                .containsExactlyInAnyOrder("DTOProduitPrix_achatNom", "DTOProduitNomPrix_venteStock");
        assertThat(response.registry()).hasSize(2);
    }

    @Test
    void typoIsReportedAtTheIdentifierPosition() {
        Preset p = presets.find("typo").orElseThrow();
        var response = service.compile(new CompileRequest(p.entity(), p.usage(), null, false));

        var error = response.diagnostics().stream().filter(d -> d.message().contains("Unknown field")).findFirst().orElseThrow();
        assertThat(error.file()).isEqualTo("usage");
        assertThat(p.usage().substring((int) error.start(), (int) error.end())).isEqualTo("DTOProduitNomPrix_ventee");
        assertThat(error.message()).contains("Did you mean 'Prix_vente'");
    }

    @Test
    void blacklistPresetFails() {
        var response = run("blacklist");

        assertThat(response.success()).isFalse();
        assertThat(response.diagnostics()).anyMatch(d -> d.message().contains("'motDePasse' of Utilisateur is blacklisted"));
        assertThat(response.generated()).extracting(PlaygroundDtos.GeneratedRecord::name).containsExactly("DTOUtilisateurEmailNom_complet");
    }

    @Test
    void aliasPresetDetectsDuplicate() {
        var response = run("alias");

        assertThat(response.registry()).anyMatch(r -> r.name().equals("Vitrine") && r.alias());
        assertThat(response.diagnostics()).anyMatch(d -> d.message().contains("same projection as Vitrine"));
    }

    @Test
    void relationsPresetFlattensAndNests() {
        var response = run("relations");

        assertThat(response.diagnostics()).noneMatch(d -> d.kind().equals("ERROR"));
        assertThat(response.generated()).extracting(PlaygroundDtos.GeneratedRecord::name).containsExactlyInAnyOrder(
                "DTOCommandeNumeroClient__nomClient__ville", "CommandeDetail", "DTOClientNomVille", "DTOLigneCommandeDesignationQuantite");
        assertThat(response.generated()).filteredOn(g -> g.name().equals("CommandeDetail")).singleElement()
                .satisfies(g -> assertThat(g.source()).contains("java.util.List<com.boutique.vente.DTOLigneCommandeDesignationQuantite> lignes"));
    }

    @Test
    void rawRelationPresetFails() {
        var response = run("relation-brute");

        assertThat(response.success()).isFalse();
        assertThat(response.diagnostics()).anyMatch(d -> d.message().contains("association to @VtpEntity Client")
                && d.message().contains("Client__nom"));
        assertThat(response.diagnostics()).anyMatch(d -> d.message().contains("'motDePasse' of Client (via client) is blacklisted"));
        assertThat(response.generated()).isEmpty();
    }

    @Test
    void extraBlacklistOptionIsApplied() {
        Preset p = presets.find("specification").orElseThrow();

        var response = service.compile(new CompileRequest(p.entity(), p.usage(), "prixAchat", false));

        assertThat(response.diagnostics()).anyMatch(d -> d.message().contains("'prixAchat' of Produit is blacklisted"));
    }

    @Test
    void oversizedSourceIsRejected() {
        String huge = "x".repeat(20_001);

        assertThatThrownBy(() -> service.compile(new CompileRequest(huge, "class A {}", null, false)))
                .isInstanceOf(PlaygroundLimitException.class)
                .hasMessageContaining("20000");
    }
}
