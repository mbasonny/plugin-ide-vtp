package dev.sonnymba.vtp.showcase;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.sonnymba.vtp.showcase.playground.PlaygroundDtos.CompileRequest;
import dev.sonnymba.vtp.showcase.playground.PresetCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Full context: seeded catalogue, registry, playground, OpenAPI and static landing page. */
@SpringBootTest
@AutoConfigureMockMvc
class ShowcaseApplicationTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private PresetCatalog presets;

    @Test
    void landingPageIsServedAtRoot() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("index.html"));
        mvc.perform(get("/index.html")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Virtual Type Projections")));
    }

    @Test
    void seededCatalogueNeverLeaksSensitiveFields() throws Exception {
        mvc.perform(get("/api/produits"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(content().string(not(containsString("margeNegociee"))))
                .andExpect(content().string(not(containsString("motDePasse"))));
        mvc.perform(get("/api/produits/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Poivre blanc de Penja"))
                .andExpect(content().string(not(containsString("demo-only"))));
    }

    @Test
    void registryExposesCompileTimeProjections() throws Exception {
        mvc.perform(get("/api/registry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("ProduitCatalogue")))
                .andExpect(jsonPath("$[*].name", hasItem("DTOProduitNomPrix_vente")))
                // main index (5 projections) merged with the test-scope one (json package)
                .andExpect(jsonPath("$[*].name", hasItem("FactureJson")))
                .andExpect(jsonPath("$.length()").value(9));
    }

    @Test
    void playgroundCompilesThroughTheApi() throws Exception {
        var preset = presets.find("specification").orElseThrow();
        String body = json.writeValueAsString(new CompileRequest(preset.entity(), preset.usage(), null, null));

        mvc.perform(post("/api/playground/compile").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.generated[*].name", hasItem("DTOProduitPrix_achatNom")));
        mvc.perform(post("/api/playground/compile").contentType(MediaType.APPLICATION_JSON).content("{\"entity\":\"\",\"usage\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/playground/presets/inconnu")).andExpect(status().isNotFound());
    }

    @Test
    void openApiAndHealthAreAvailable() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("VTP Showcase API"));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
