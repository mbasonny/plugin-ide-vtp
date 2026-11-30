package dev.sonnymba.vtp.showcase.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.sonnymba.vtp.annotations.VtpAlias;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;

/** Generated records with Spring Boot's own ObjectMapper: nested records, round trip, no recursion. */
@JsonTest
@VtpAlias(name = "FactureJson", target = "DTOFactureNumeroAbonneLignes",
        nested = {"abonne=DTOAbonneNom", "lignes=DTOLigneFactureLibelleMontant"})
class JacksonSerializationTest {

    @Autowired
    private ObjectMapper mapper;

    private Facture facture;

    @BeforeEach
    void setUp() {
        Abonne abonne = new Abonne();
        abonne.setNom("Ngono");
        abonne.setMotDePasse("secret-123");
        facture = new Facture();
        facture.setNumero("F-2026-001");
        facture.setAbonne(abonne);
        LigneFacture ligne = new LigneFacture();
        ligne.setLibelle("Fibre 1 Gb/s");
        ligne.setMontant(new BigDecimal("15000"));
        ligne.setFacture(facture);
        facture.getLignes().add(ligne);
    }

    @Test
    @DisplayName("the raw entity graph loops in JSON; the projection does not")
    void rawEntityLoopsButProjectionDoesNot() throws Exception {
        assertThatThrownBy(() -> mapper.writeValueAsString(facture)).isInstanceOf(JsonMappingException.class);

        String json = mapper.writeValueAsString(FactureJson.of(facture));

        assertThat(json).isEqualTo("{\"numero\":\"F-2026-001\",\"abonne\":{\"nom\":\"Ngono\"},"
                + "\"lignes\":[{\"libelle\":\"Fibre 1 Gb/s\",\"montant\":15000}]}");
        assertThat(json).doesNotContain("secret");
    }

    @Test
    @DisplayName("records deserialize through their canonical constructor, nested ones included")
    void roundTrip() throws Exception {
        FactureJson dto = FactureJson.of(facture);

        FactureJson back = mapper.readValue(mapper.writeValueAsString(dto), FactureJson.class);

        assertThat(back).isEqualTo(dto);
    }

    @Test
    @DisplayName("flattened components serialize as plain properties")
    void flattened() throws Exception {
        assertThat(mapper.writeValueAsString(DTOFactureNumeroAbonne__nom.of(facture)))
                .isEqualTo("{\"numero\":\"F-2026-001\",\"abonneNom\":\"Ngono\"}");
    }

    @Test
    @DisplayName("repository-style usage: of(Optional) and ofAll(Iterable) take Spring Data return types directly")
    void repositoryStyle() {
        Iterable<Facture> findAll = List.of(facture, new Facture());

        assertThat(DTOFactureNumeroAbonne__nom.of(Optional.of(facture)).abonneNom()).isEqualTo("Ngono");
        assertThat(DTOFactureNumeroAbonne__nom.of(Optional.empty())).isNull();
        assertThat(DTOFactureNumeroAbonne__nom.ofAll(findAll)).extracting(DTOFactureNumeroAbonne__nom::numero)
                .containsExactly("F-2026-001", null);
    }
}
