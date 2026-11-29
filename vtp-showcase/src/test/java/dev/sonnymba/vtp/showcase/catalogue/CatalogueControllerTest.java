package dev.sonnymba.vtp.showcase.catalogue;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.sonnymba.vtp.showcase.catalogue.api.CatalogueController;
import dev.sonnymba.vtp.showcase.catalogue.domain.Categorie;
import dev.sonnymba.vtp.showcase.catalogue.domain.DTOProduitNomPrix_vente;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitCatalogue;
import dev.sonnymba.vtp.showcase.catalogue.domain.ProduitDetail;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CatalogueController.class)
class CatalogueControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CatalogueService service;

    private static final Instant T0 = Instant.parse("2026-09-01T12:00:00Z");

    private static ProduitDetail detail(long id) {
        return new ProduitDetail(id, "EPI-001", "Poivre blanc de Penja", "250 g", Categorie.EPICES, "Penja, Cameroun",
                new BigDecimal("5900"), new BigDecimal("3200"), 140, T0, T0);
    }

    @Test
    void listsCatalogueWithGeneratedProjection() throws Exception {
        given(service.catalogue(Categorie.EPICES)).willReturn(List.of(
                new ProduitCatalogue(1L, "EPI-001", "Poivre blanc de Penja", Categorie.EPICES, new BigDecimal("5900"), 140)));

        mvc.perform(get("/api/produits").param("categorie", "EPICES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].reference").value("EPI-001"))
                .andExpect(jsonPath("$[0].prixVente").value(5900))
                .andExpect(jsonPath("$[0].prixAchat").doesNotExist());
    }

    @Test
    void invalidCategoryIsA400() throws Exception {
        mvc.perform(get("/api/produits").param("categorie", "VOITURES"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid parameter"));
    }

    @Test
    void priceTagUsesTheSpecificationProjection() throws Exception {
        given(service.etiquette(1L)).willReturn(new DTOProduitNomPrix_vente("Poivre blanc de Penja", new BigDecimal("5900")));

        mvc.perform(get("/api/produits/1/etiquette"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Poivre blanc de Penja"))
                .andExpect(jsonPath("$.prixVente").value(5900));
    }

    @Test
    void unknownProductIsA404ProblemDetail() throws Exception {
        given(service.detail(99L)).willThrow(new ProduitIntrouvableException(99L));

        mvc.perform(get("/api/produits/99"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE))
                .andExpect(jsonPath("$.detail").value("Produit 99 introuvable"));
    }

    @Test
    void constraintsCopiedFromTheEntityAreValidated() throws Exception {
        String body = """
                {"reference":"poivre","nom":"","prixAchat":-1,"prixVente":10,"stock":-5,"categorie":"EPICES"}
                """;

        mvc.perform(post("/api/produits").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reference").value("format attendu : ABC-123"))
                .andExpect(jsonPath("$.errors.nom").exists())
                .andExpect(jsonPath("$.errors.prixAchat").exists())
                .andExpect(jsonPath("$.errors.stock").exists());
        verify(service, never()).creer(any());
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        given(service.creer(any())).willReturn(detail(9L));
        String body = """
                {"reference":"EPI-009","nom":"Poivre noir","prixAchat":1000,"prixVente":2000,"stock":5,"categorie":"EPICES"}
                """;

        mvc.perform(post("/api/produits").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/produits/9"))
                .andExpect(jsonPath("$.id").value(9));
    }

    @Test
    void duplicateReferenceIsA409() throws Exception {
        given(service.creer(any())).willThrow(new ReferenceDejaUtiliseeException("EPI-001"));
        String body = """
                {"reference":"EPI-001","nom":"Doublon","prixVente":2000,"stock":5}
                """;

        mvc.perform(post("/api/produits").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void patchValidatesAndMerges() throws Exception {
        given(service.mettreAJour(eq(1L), any())).willReturn(detail(1L));

        mvc.perform(patch("/api/produits/1").contentType(MediaType.APPLICATION_JSON).content("{\"stock\":-3}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/produits/1").contentType(MediaType.APPLICATION_JSON).content("{\"stock\":120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value("EPI-001"));
    }

    @Test
    void malformedJsonIsA400() throws Exception {
        mvc.perform(post("/api/produits").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Malformed request"));
    }

    @Test
    void deleteReturns204Or404() throws Exception {
        mvc.perform(delete("/api/produits/1")).andExpect(status().isNoContent());
        willThrow(new ProduitIntrouvableException(5L)).given(service).supprimer(5L);
        mvc.perform(delete("/api/produits/5")).andExpect(status().isNotFound());
    }
}
