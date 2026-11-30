package dev.sonnymba.vtp.processor;

import static org.assertj.core.api.Assertions.assertThat;

import dev.sonnymba.vtp.annotations.VtpEntity;
import dev.sonnymba.vtp.tooling.VtpCompiler;
import dev.sonnymba.vtp.tooling.VtpCompiler.Mode;
import dev.sonnymba.vtp.tooling.VtpCompiler.Source;
import jakarta.validation.constraints.NotBlank;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** End-to-end tests of associations: flattening ({@code Client__nom}), nesting and raw-relation errors. */
class RelationsCompilationTest {

    static final String ADRESSE = """
            package com.acme.vente;

            /** Embeddable-style value object: not an entity. */
            public class Adresse {
                private String ville;
                private String codePostal;
                public String getVille() { return ville; }
                public void setVille(String ville) { this.ville = ville; }
                public String getCodePostal() { return codePostal; }
                public void setCodePostal(String codePostal) { this.codePostal = codePostal; }
            }
            """;

    static final String CLIENT = """
            package com.acme.vente;

            import dev.sonnymba.vtp.annotations.VtpEntity;
            import jakarta.validation.constraints.NotBlank;

            @VtpEntity
            public class Client {
                private Long id;
                @NotBlank
                private String nom;
                private int age;
                private String password;
                private Adresse adresse;
                public Long getId() { return id; }
                public void setId(Long id) { this.id = id; }
                public String getNom() { return nom; }
                public void setNom(String nom) { this.nom = nom; }
                public int getAge() { return age; }
                public void setAge(int age) { this.age = age; }
                public String getPassword() { return password; }
                public Adresse getAdresse() { return adresse; }
                public void setAdresse(Adresse adresse) { this.adresse = adresse; }
            }
            """;

    static final String LIGNE = """
            package com.acme.vente;

            import dev.sonnymba.vtp.annotations.VtpEntity;

            @VtpEntity
            public class LigneCommande {
                private String designation;
                private int quantite;
                private Commande commande; // back-reference: bidirectional association
                public String getDesignation() { return designation; }
                public void setDesignation(String designation) { this.designation = designation; }
                public int getQuantite() { return quantite; }
                public void setQuantite(int quantite) { this.quantite = quantite; }
                public Commande getCommande() { return commande; }
                public void setCommande(Commande commande) { this.commande = commande; }
            }
            """;

    static final String COMMANDE = """
            package com.acme.vente;

            import dev.sonnymba.vtp.annotations.VtpEntity;
            import java.util.ArrayList;
            import java.util.List;
            import java.util.Map;

            @VtpEntity
            public class Commande {
                private Long id;
                private String numero;
                private Client client;
                private List<LigneCommande> lignes = new ArrayList<>();
                private Map<String, Client> parrains;
                public Long getId() { return id; }
                public void setId(Long id) { this.id = id; }
                public String getNumero() { return numero; }
                public void setNumero(String numero) { this.numero = numero; }
                public Client getClient() { return client; }
                public void setClient(Client client) { this.client = client; }
                public List<LigneCommande> getLignes() { return lignes; }
                public void setLignes(List<LigneCommande> lignes) { this.lignes = lignes; }
                public Map<String, Client> getParrains() { return parrains; }
            }
            """;

    private final VtpCompiler compiler = new VtpCompiler(List.of(
            VtpCompiler.locationOf(VtpEntity.class), VtpCompiler.locationOf(NotBlank.class)));

    private VtpCompiler.Result compile(Mode mode, String... usages) {
        List<Source> sources = new ArrayList<>(List.of(Source.of(ADRESSE), Source.of(CLIENT), Source.of(LIGNE), Source.of(COMMANDE)));
        for (String usage : usages) {
            sources.add(Source.of(usage));
        }
        return compiler.compile(sources, Map.of(), mode);
    }

    private static String usage(String body) {
        return """
                package com.acme.vente.service;

                import com.acme.vente.*;
                import dev.sonnymba.vtp.annotations.VtpAlias;

                %s
                """.formatted(body);
    }

    private static String vtpErrors(VtpCompiler.Result result) {
        return String.join("\n", result.errors().stream().map(VtpCompiler.Problem::message).filter(m -> m.contains("[VTP]")).toList());
    }

    /** Loads the classes of a FULL compilation. */
    private record Loaded(ClassLoader loader) {
        Class<?> type(String simpleName) throws ClassNotFoundException {
            return loader.loadClass("com.acme.vente." + simpleName);
        }

        Object create(String simpleName) throws Exception {
            return type(simpleName).getConstructor().newInstance();
        }

        void set(Object target, String setter, Class<?> type, Object value) throws Exception {
            target.getClass().getMethod(setter, type).invoke(target, value);
        }

        Object get(Object target, String accessor) throws Exception {
            return target.getClass().getMethod(accessor).invoke(target);
        }

        Object of(String dto, Object entity) throws Exception {
            return type(dto).getMethod("of", entity.getClass()).invoke(null, entity);
        }
    }

    private Loaded load(VtpCompiler.Result result) {
        assertThat(result.errors()).isEmpty();
        return new Loaded(VtpCompiler.classLoader(result, getClass().getClassLoader()));
    }

    // ------------------------------------------------------------------ flattening

    @Test
    @DisplayName("Client__nom flattens a to-one association into a null-safe String clientNom")
    void flattensOneLevel() throws Exception {
        var result = compile(Mode.FULL, usage("class S { DTOCommandeNumeroClient__nom x; }"));
        assertThat(result.generatedSource("DTOCommandeNumeroClient__nom"))
                .contains("String clientNom")
                .contains("source.getClient() == null ? null : source.getClient().getNom()");

        Loaded l = load(result);
        assertThat(l.type("DTOCommandeNumeroClient__nom").getRecordComponents())
                .extracting(RecordComponent::getName).containsExactly("numero", "clientNom");
        Object commande = l.create("Commande");
        l.set(commande, "setNumero", String.class, "CMD-1");
        assertThat(l.of("DTOCommandeNumeroClient__nom", commande)).hasToString("DTOCommandeNumeroClient__nom[numero=CMD-1, clientNom=null]");

        Object client = l.create("Client");
        l.set(client, "setNom", String.class, "Ngono");
        l.set(commande, "setClient", l.type("Client"), client);
        assertThat(l.of("DTOCommandeNumeroClient__nom", commande)).hasToString("DTOCommandeNumeroClient__nom[numero=CMD-1, clientNom=Ngono]");
    }

    @Test
    @DisplayName("Client__adresse__ville navigates several levels, through an embeddable; primitives are boxed")
    void flattensSeveralLevels() throws Exception {
        Loaded l = load(compile(Mode.FULL, usage("class S { DTOCommandeClient__adresse__villeClient__age x; }")));
        Class<?> dto = l.type("DTOCommandeClient__adresse__villeClient__age");
        assertThat(dto.getRecordComponents()).extracting(RecordComponent::getName).containsExactly("clientAdresseVille", "clientAge");
        assertThat(dto.getRecordComponents()[1].getType()).isEqualTo(Integer.class);

        Object commande = l.create("Commande");
        assertThat(l.of(dto.getSimpleName(), commande)).hasToString(dto.getSimpleName() + "[clientAdresseVille=null, clientAge=null]");
        Object client = l.create("Client");
        l.set(client, "setAge", int.class, 41);
        l.set(commande, "setClient", l.type("Client"), client);
        assertThat(l.of(dto.getSimpleName(), commande)).hasToString(dto.getSimpleName() + "[clientAdresseVille=null, clientAge=41]");
        Object adresse = l.create("Adresse");
        l.set(adresse, "setVille", String.class, "Douala");
        l.set(client, "setAdresse", l.type("Adresse"), adresse);
        assertThat(l.of(dto.getSimpleName(), commande)).hasToString(dto.getSimpleName() + "[clientAdresseVille=Douala, clientAge=41]");
    }

    @Test
    @DisplayName("toEntity() and merge() never write flattened fields nor associations")
    void flattenedFieldsAreNeverWritten() throws Exception {
        var result = compile(Mode.FULL, usage("class S { DTOCommandeNumeroClient__nom x; }"));
        assertThat(result.generatedSource("DTOCommandeNumeroClient__nom"))
                .doesNotContain("setClient").contains("// sanitised, never merged: clientNom");

        Loaded l = load(result);
        Object dto = l.type("DTOCommandeNumeroClient__nom").getConstructors()[0].newInstance("CMD-2", "Pirate");
        Object fresh = l.get(dto, "toEntity");
        assertThat(l.get(fresh, "getNumero")).isEqualTo("CMD-2");
        assertThat(l.get(fresh, "getClient")).isNull();

        Object existing = l.create("Commande");
        Object client = l.create("Client");
        l.set(client, "setNom", String.class, "Ngono");
        l.set(existing, "setClient", l.type("Client"), client);
        l.type("DTOCommandeNumeroClient__nom").getMethod("merge", l.type("Commande")).invoke(dto, existing);
        assertThat(l.get(existing, "getNumero")).isEqualTo("CMD-2");
        assertThat(l.get(l.get(existing, "getClient"), "getNom")).isEqualTo("Ngono");
    }

    // ------------------------------------------------------------------ raw relations

    @Test
    @DisplayName("projecting a to-one association raw is a compile error suggesting __field or nested")
    void rawToOneIsAnError() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOCommandeNumeroClient x; }"));

        assertThat(result.success()).isFalse();
        assertThat(result.generated()).isEmpty();
        assertThat(vtpErrors(result))
                .contains("Field 'client' of Commande is an association to @VtpEntity Client")
                .contains("Flatten it with 'Client__nom' (component clientNom)")
                .contains("nested = \"client=DTOClientNom\"");
    }

    @Test
    @DisplayName("projecting a collection of entities raw is a compile error suggesting nested")
    void rawCollectionIsAnError() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOCommandeNumeroLignes x; }"));

        assertThat(vtpErrors(result))
                .contains("Field 'lignes' of Commande is a collection of @VtpEntity LigneCommande")
                .contains("nested = \"lignes=DTOLigneCommandeDesignation\"");
    }

    @Test
    void rawAssociationAtTheEndOfAPathIsAnError() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOLigneCommandeCommande__client x; }"));

        assertThat(vtpErrors(result)).contains("Field 'client' of Commande is an association to @VtpEntity Client")
                .contains("Client__nom");
    }

    @Test
    void entitiesInsideMapsCannotBeProjected() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOCommandeParrains x; }"));

        assertThat(vtpErrors(result)).contains("'parrains' of Commande holds @VtpEntity Client inside a Map");
    }

    @Test
    void cannotFlattenThroughACollection() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOCommandeLignes__quantite x; }"));

        assertThat(vtpErrors(result)).contains("Cannot flatten through 'lignes' of Commande").contains("nested = \"lignes=");
    }

    @Test
    void cannotNavigateIntoAJdkType() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOCommandeNumero__length x; }"));

        assertThat(vtpErrors(result)).contains("Cannot navigate into 'numero' of Commande (String)");
    }

    @Test
    void invalidPathsAreRejected() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOCommandeClient___nom x; }"));

        assertThat(vtpErrors(result)).contains("Invalid navigation 'Client___nom'");
    }

    // ------------------------------------------------------------------ security

    @Test
    @DisplayName("the blacklist applies through navigation: Client__password fails the build")
    void blacklistAppliesThroughNavigation() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOCommandeNumeroClient__password x; }"));

        assertThat(vtpErrors(result)).contains("Field 'password' of Client (via client) is blacklisted");
        assertThat(result.generated()).isEmpty();
    }

    @Test
    void unknownFieldThroughNavigationHasASuggestion() {
        var result = compile(Mode.GENERATE_ONLY, usage("class S { DTOCommandeClient__nomm x; }"));

        assertThat(vtpErrors(result)).contains("Unknown field 'nomm' on Client").contains("Did you mean 'nom'?");
    }

    @Test
    void blacklistAppliesInsideNestedProjections() {
        var result = compile(Mode.GENERATE_ONLY, usage("""
                @VtpAlias(name = "CommandeVue", target = "DTOCommandeNumeroClient", nested = "client=DTOClientNomPassword")
                class S { CommandeVue x; }
                """));

        assertThat(vtpErrors(result)).contains("'password' of Client is blacklisted").contains("nested projection DTOClientNomPassword is invalid");
    }

    // ------------------------------------------------------------------ nesting

    private static final String DETAIL = """
            @VtpAlias(name = "CommandeDetail", target = "DTOCommandeNumeroClientLignes",
                      nested = {"client=DTOClientNomAdresse__ville", "lignes=DTOLigneCommandeDesignationQuantite"})
            class S { CommandeDetail x; }
            """;

    @Test
    @DisplayName("nested: to-one becomes a nested record, collections a List filled by ofAll()")
    void nestedProjections() throws Exception {
        var result = compile(Mode.FULL, usage(DETAIL));
        assertThat(result.generated()).extracting(VtpCompiler.Generated::qualifiedName).containsExactlyInAnyOrder(
                "com.acme.vente.CommandeDetail", "com.acme.vente.DTOClientNomAdresse__ville", "com.acme.vente.DTOLigneCommandeDesignationQuantite");
        assertThat(result.generatedSource("CommandeDetail"))
                .contains("com.acme.vente.DTOClientNomAdresse__ville client")
                .contains("java.util.List<com.acme.vente.DTOLigneCommandeDesignationQuantite> lignes")
                .contains("com.acme.vente.DTOClientNomAdresse__ville.of(source.getClient())")
                .contains("com.acme.vente.DTOLigneCommandeDesignationQuantite.ofAll(source.getLignes())");
        assertThat(result.resources().get("META-INF/vtp/projections.idx"))
                .contains("CommandeDetail=com.acme.vente.CommandeDetail|com.acme.vente.Commande|numero,client>com.acme.vente.DTOClientNomAdresse__ville,"
                        + "lignes>com.acme.vente.DTOLigneCommandeDesignationQuantite|alias");

        Loaded l = load(result);
        Object commande = l.create("Commande");
        l.set(commande, "setNumero", String.class, "CMD-3");
        assertThat(l.of("CommandeDetail", commande)).hasToString("CommandeDetail[numero=CMD-3, client=null, lignes=[]]");

        Object client = l.create("Client");
        l.set(client, "setNom", String.class, "Tremblay");
        l.set(commande, "setClient", l.type("Client"), client);
        Object ligne = l.create("LigneCommande");
        l.set(ligne, "setDesignation", String.class, "Miel d'Oku");
        l.set(ligne, "setQuantite", int.class, 2);
        l.set(ligne, "setCommande", l.type("Commande"), commande); // cycle in the object graph
        @SuppressWarnings("unchecked")
        List<Object> lignes = (List<Object>) l.get(commande, "getLignes");
        lignes.add(ligne);

        assertThat(l.of("CommandeDetail", commande)).hasToString("CommandeDetail[numero=CMD-3, "
                + "client=DTOClientNomAdresse__ville[nom=Tremblay, adresseVille=null], "
                + "lignes=[DTOLigneCommandeDesignationQuantite[designation=Miel d'Oku, quantite=2]]]");
    }

    @Test
    @DisplayName("nested projections are never written back by toEntity() / merge()")
    void nestedAreNeverWritten() {
        String source = compile(Mode.GENERATE_ONLY, usage(DETAIL)).generatedSource("CommandeDetail");

        assertThat(source).contains("entity.setNumero(this.numero);")
                .doesNotContain("setClient(").doesNotContain("setLignes(")
                .contains("// sanitised, never merged: client, lignes");
    }

    @Test
    void nestedReusesAnExistingRecordOfTheSameProjection() {
        var result = compile(Mode.FULL, usage("""
                @VtpAlias(name = "ClientCourt", target = "DTOClientNom")
                @VtpAlias(name = "CommandeVue", target = "DTOCommandeNumeroClient", nested = "client=DTOClientNom")
                class S { CommandeVue x; ClientCourt y; }
                """));

        assertThat(result.errors()).isEmpty();
        assertThat(result.generatedSource("CommandeVue")).contains("com.acme.vente.ClientCourt client");
        assertThat(result.generated()).hasSize(2);
    }

    @Test
    void nestedKeyMustBeAnAssociation() {
        var result = compile(Mode.GENERATE_ONLY, usage("""
                @VtpAlias(name = "V", target = "DTOCommandeNumero", nested = "numero=DTOClientNom")
                class S { V x; }
                """));

        assertThat(vtpErrors(result)).contains("'numero' is not an association of Commande");
    }

    @Test
    void nestedKeyMustBeProjected() {
        var result = compile(Mode.GENERATE_ONLY, usage("""
                @VtpAlias(name = "V", target = "DTOCommandeNumero", nested = "client=DTOClientNom")
                class S { V x; }
                """));

        assertThat(vtpErrors(result)).contains("nested = \"client=...\" does not match any association projected by DTOCommandeNumero");
    }

    @Test
    void nestedEntityMustMatchTheAssociation() {
        var result = compile(Mode.GENERATE_ONLY, usage("""
                @VtpAlias(name = "V", target = "DTOCommandeClient", nested = "client=DTOLigneCommandeQuantite")
                class S { V x; }
                """));

        assertThat(vtpErrors(result)).contains("nested projection DTOLigneCommandeQuantite projects LigneCommande but 'client' holds Client");
    }

    @Test
    void nestedEntryMustBeWellFormed() {
        var result = compile(Mode.GENERATE_ONLY, usage("""
                @VtpAlias(name = "V", target = "DTOCommandeClient", nested = "client")
                class S { V x; }
                """));

        assertThat(vtpErrors(result)).contains("must read association=DTOName");
    }

    @Test
    @DisplayName("cycles cannot be expressed: nested names must be canonical, and canonical names cannot nest")
    void cyclesAreRejectedAtCompileTime() {
        var throughAlias = compile(Mode.GENERATE_ONLY, usage("""
                @VtpAlias(name = "LigneVue", target = "DTOLigneCommandeQuantiteCommande", nested = "commande=CommandeVue")
                @VtpAlias(name = "CommandeVue", target = "DTOCommandeNumeroLignes", nested = "lignes=LigneVue")
                class S { CommandeVue x; }
                """));
        assertThat(vtpErrors(throughAlias)).contains("must be a canonical DTO name").contains("rules out cycles");

        var backReference = compile(Mode.GENERATE_ONLY, usage("""
                @VtpAlias(name = "CommandeVue", target = "DTOCommandeNumeroLignes", nested = "lignes=DTOLigneCommandeQuantiteCommande")
                class S { CommandeVue x; }
                """));
        assertThat(vtpErrors(backReference)).contains("Field 'commande' of LigneCommande is an association to @VtpEntity Commande");
        assertThat(backReference.generated()).isEmpty();
    }
}
