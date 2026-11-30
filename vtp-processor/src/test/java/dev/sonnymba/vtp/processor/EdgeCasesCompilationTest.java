package dev.sonnymba.vtp.processor;

import static org.assertj.core.api.Assertions.assertThat;

import dev.sonnymba.vtp.annotations.VtpEntity;
import dev.sonnymba.vtp.tooling.VtpCompiler;
import dev.sonnymba.vtp.tooling.VtpCompiler.Mode;
import dev.sonnymba.vtp.tooling.VtpCompiler.Source;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Audit of the edge cases a reviewer is likely to try. Each test compiles with the real javac. */
class EdgeCasesCompilationTest {

    private final VtpCompiler compiler = new VtpCompiler(List.of(
            VtpCompiler.locationOf(VtpEntity.class), VtpCompiler.locationOf(NotBlank.class)));

    private VtpCompiler.Result compile(Mode mode, String... sources) {
        return compiler.compile(List.of(sources).stream().map(Source::of).toList(), Map.of(), mode);
    }

    private static String vtpErrors(VtpCompiler.Result result) {
        return String.join("\n", result.errors().stream().map(VtpCompiler.Problem::message).toList());
    }

    private ClassLoader loader(VtpCompiler.Result result) {
        assertThat(result.errors()).isEmpty();
        return VtpCompiler.classLoader(result, getClass().getClassLoader());
    }

    // ------------------------------------------------------------------ inheritance

    @Test
    @DisplayName("fields of a generic @MappedSuperclass-style parent are projected with their resolved type")
    void inheritedFieldsOfAGenericSuperclass() throws Exception {
        String base = """
                package com.acme;
                public abstract class BaseEntity<ID> {
                    private ID id;
                    private java.time.LocalDateTime createdAt;
                    public ID getId() { return id; }
                    public void setId(ID id) { this.id = id; }
                    public java.time.LocalDateTime getCreatedAt() { return createdAt; }
                }
                """;
        String produit = """
                package com.acme;
                @dev.sonnymba.vtp.annotations.VtpEntity
                public class Produit extends BaseEntity<Long> {
                    private String nom;
                    public String getNom() { return nom; }
                    public void setNom(String nom) { this.nom = nom; }
                }
                """;
        var result = compile(Mode.FULL, base, produit, "package com.acme; class S { DTOProduitIdCreated_atNom x; }");

        assertThat(result.generatedSource("DTOProduitIdCreated_atNom")).contains("Long id,").contains("String nom");
        Class<?> dto = loader(result).loadClass("com.acme.DTOProduitIdCreated_atNom");
        assertThat(dto.getRecordComponents()).extracting(RecordComponent::getType)
                .containsExactly(Long.class, java.time.LocalDateTime.class, String.class);
        assertThat(result.generatedSource("DTOProduitIdCreated_atNom")).doesNotContain("setId(").doesNotContain("setCreatedAt(");
    }

    // ------------------------------------------------------------------ value types

    private static final String TYPES = """
            package com.acme;

            import java.util.*;

            @dev.sonnymba.vtp.annotations.VtpEntity
            public class Fiche {
                public enum Niveau { BRONZE, OR }
                private Niveau niveau = Niveau.OR;
                private boolean actif = true;
                private Boolean premium = Boolean.TRUE;
                private boolean isVerifie = true;
                private List<String> tags = new ArrayList<>(List.of("bio"));
                private Map<String, Integer> stocks = new HashMap<>(Map.of("Douala", 3));
                private String[] alias = {"a"};
                private byte[] photo = {1, 2};
                private String surnom = "Coco";
                private Adresse adresse = new Adresse();
                public Niveau getNiveau() { return niveau; }
                public boolean isActif() { return actif; }
                public Boolean isPremium() { return premium; }
                public boolean isVerifie() { return isVerifie; }
                public List<String> getTags() { return tags; }
                public void setTags(List<String> tags) { this.tags = tags; }
                public Map<String, Integer> getStocks() { return stocks; }
                public String[] getAlias() { return alias; }
                public byte[] getPhoto() { return photo; }
                public Optional<String> getSurnom() { return Optional.ofNullable(surnom); }
                public void setSurnom(String surnom) { this.surnom = surnom; }
                public Adresse getAdresse() { return adresse; }
            }
            """;

    private static final String ADRESSE = """
            package com.acme;
            public class Adresse {
                private String ville = "Yaoundé";
                public String getVille() { return ville; }
            }
            """;

    @Test
    @DisplayName("enums, boolean isX() (primitive, wrapper, isX field), generics, arrays")
    void valueTypes() throws Exception {
        var result = compile(Mode.FULL, TYPES, ADRESSE,
                "package com.acme; class S { DTOFicheNiveauActifPremiumIs_verifieTagsStocksAliasPhoto x; }");
        String source = result.generatedSource("DTOFicheNiveauActifPremiumIs_verifieTagsStocksAliasPhoto");
        assertThat(source).contains("com.acme.Fiche.Niveau niveau", "Boolean premium", "boolean isVerifie",
                "java.util.List<String> tags", "java.util.Map<String, Integer> stocks", "String[] alias", "byte[] photo",
                "source.isPremium()", "source.isVerifie()");

        ClassLoader l = loader(result);
        Object fiche = l.loadClass("com.acme.Fiche").getConstructor().newInstance();
        Object dto = l.loadClass("com.acme.DTOFicheNiveauActifPremiumIs_verifieTagsStocksAliasPhoto").getMethod("of", fiche.getClass())
                .invoke(null, fiche);
        assertThat(dto.toString()).contains("niveau=OR", "actif=true", "premium=true", "isVerifie=true", "tags=[bio]", "stocks={Douala=3}");
        // documented limitation: collections and arrays are shared by reference, not copied
        assertThat(dto.getClass().getMethod("tags").invoke(dto)).isSameAs(fiche.getClass().getMethod("getTags").invoke(fiche));
        assertThat(dto.getClass().getMethod("alias").invoke(dto)).isSameAs(fiche.getClass().getMethod("getAlias").invoke(fiche));
    }

    @Test
    @DisplayName("Optional<T> getter over a T field: the component is T, unwrapped with orElse(null), and writable")
    void optionalGetters() throws Exception {
        var result = compile(Mode.FULL, TYPES, ADRESSE, "package com.acme; class S { DTOFicheSurnom x; }");
        assertThat(result.generatedSource("DTOFicheSurnom"))
                .contains("String surnom", "source.getSurnom().orElse(null)", "target.setSurnom(this.surnom)");

        ClassLoader l = loader(result);
        Object fiche = l.loadClass("com.acme.Fiche").getConstructor().newInstance();
        Object dto = l.loadClass("com.acme.DTOFicheSurnom").getMethod("of", fiche.getClass()).invoke(null, fiche);
        assertThat(dto).hasToString("DTOFicheSurnom[surnom=Coco]");
    }

    @Test
    @DisplayName("an embeddable-style value object is copied by reference, or flattened with Adresse__ville")
    void embeddables() throws Exception {
        var result = compile(Mode.FULL, TYPES, ADRESSE, "package com.acme; class S { DTOFicheAdresse x; DTOFicheAdresse__ville y; }");
        assertThat(result.generatedSource("DTOFicheAdresse")).contains("com.acme.Adresse adresse");
        assertThat(result.generatedSource("DTOFicheAdresse__ville")).contains("String adresseVille");

        ClassLoader l = loader(result);
        Object fiche = l.loadClass("com.acme.Fiche").getConstructor().newInstance();
        Object flat = l.loadClass("com.acme.DTOFicheAdresse__ville").getMethod("of", fiche.getClass()).invoke(null, fiche);
        assertThat(flat).hasToString("DTOFicheAdresse__ville[adresseVille=Yaoundé]");
    }

    @Test
    @DisplayName("an entity that is itself a record: accessors are used, no toEntity()/merge()")
    void recordEntities() throws Exception {
        String pays = """
                package com.acme;
                @dev.sonnymba.vtp.annotations.VtpEntity
                public record Pays(String code, String nom, long population) {}
                """;
        var result = compile(Mode.FULL, pays, "package com.acme; class S { DTOPaysNomPopulation x; }");
        String source = result.generatedSource("DTOPaysNomPopulation");
        assertThat(source).contains("source.nom()", "source.population()").doesNotContain("toEntity()").doesNotContain("merge(");

        ClassLoader l = loader(result);
        Object cameroun = l.loadClass("com.acme.Pays").getConstructors()[0].newInstance("CM", "Cameroun", 28_000_000L);
        Object dto = l.loadClass("com.acme.DTOPaysNomPopulation").getMethod("of", cameroun.getClass()).invoke(null, cameroun);
        assertThat(dto).hasToString("DTOPaysNomPopulation[nom=Cameroun, population=28000000]");
    }

    // ------------------------------------------------------------------ naming

    private static final String CLIENTS = """
            package com.acme;
            @dev.sonnymba.vtp.annotations.VtpEntity
            public class Client {
                private String nom;
                private String nomComplet;
                private boolean premium;
                public String getNom() { return nom; }
                public String getNomComplet() { return nomComplet; }
                public boolean isPremium() { return premium; }
            }
            """;

    private static final String CLIENT_PREMIUM = """
            package com.acme;
            @dev.sonnymba.vtp.annotations.VtpEntity
            public class ClientPremium {
                private String nom;
                public String getNom() { return nom; }
            }
            """;

    @Test
    @DisplayName("Nom vs NomComplet: compound fields need an underscore, and the error says so")
    void fieldNamesThatArePrefixes() {
        var ok = compile(Mode.GENERATE_ONLY, CLIENTS, "package com.acme; class S { DTOClientNomNom_complet x; }");
        assertThat(ok.errors()).isEmpty();
        assertThat(ok.generatedSource("DTOClientNomNom_complet")).contains("String nom,", "String nomComplet");

        var wrong = compile(Mode.GENERATE_ONLY, CLIENTS, "package com.acme; class S { DTOClientNomComplet x; }");
        assertThat(vtpErrors(wrong)).contains("Unknown field 'Complet'")
                .contains("Compound fields need an underscore: write 'Nom_complet' for nomComplet");
    }

    @Test
    @DisplayName("Client vs ClientPremium: the longest entity name wins; reorder the fields to reach Client.premium")
    void entityNamesThatArePrefixes() {
        var result = compile(Mode.GENERATE_ONLY, CLIENTS, CLIENT_PREMIUM,
                "package com.acme; class S { DTOClientPremiumNom x; DTOClientNomPremium y; }");

        assertThat(result.errors()).isEmpty();
        assertThat(result.registry()).extracting(ProjectionRegistry.Entry::entity)
                .containsExactly("com.acme.ClientPremium", "com.acme.Client");
    }

    @Test
    @DisplayName("accented identifiers: entity Élève, field prénom")
    void nonAsciiIdentifiers() throws Exception {
        String eleve = """
                package com.acme;
                @dev.sonnymba.vtp.annotations.VtpEntity
                public class Élève {
                    private String prénom = "Aïcha";
                    private int âge = 12;
                    public String getPrénom() { return prénom; }
                    public int getÂge() { return âge; }
                }
                """;
        var result = compile(Mode.FULL, eleve, "package com.acme; class S { DTOÉlèvePrénomÂge x; }");

        ClassLoader l = loader(result);
        Object e = l.loadClass("com.acme.Élève").getConstructor().newInstance();
        Object dto = l.loadClass("com.acme.DTOÉlèvePrénomÂge").getMethod("of", e.getClass()).invoke(null, e);
        assertThat(dto).hasToString("DTOÉlèvePrénomÂge[prénom=Aïcha, âge=12]");
    }

    @Test
    @DisplayName("very long names: a clear error above the 255-byte file name limit, with the alias as the way out")
    void veryLongNames() {
        String fields = "Nom".repeat(81); // 3 + 6 + 243 characters
        var result = compile(Mode.GENERATE_ONLY, CLIENTS, "package com.acme; class S { DTOClient" + fields + " x; }");

        assertThat(vtpErrors(result)).contains("bytes, above the 255-byte file name limit").contains("@VtpAlias");
        assertThat(result.generated()).isEmpty();
    }

    @Test
    @DisplayName("the same projection with another field order is reported as a duplicate")
    void sameProjectionDifferentOrder() {
        var result = compile(Mode.GENERATE_ONLY, CLIENTS, "package com.acme; class S { DTOClientNomPremium x; DTOClientPremiumNom y; }");

        assertThat(vtpErrors(result)).contains("DTOClientPremiumNom describes the same projection as DTOClientNomPremium");
    }

    // ------------------------------------------------------------------ syntax tree scan

    @Nested
    @DisplayName("syntax tree scan: every usage of a projection name is found, and only identifiers count")
    class Scan {

        @Test
        @DisplayName("a name used only as a generic type argument")
        void nameInGenerics() {
            var result = compile(Mode.GENERATE_ONLY, CLIENTS,
                    "package com.acme; import java.util.*; class S { Map<String, List<DTOClientNom>> byCity; }");

            assertThat(result.errors()).isEmpty();
            assertThat(result.generatedSource("DTOClientNom")).contains("record DTOClientNom(");
        }

        @Test
        @DisplayName("a name used only as the type of a local variable")
        void nameInLocalVariable() {
            var result = compile(Mode.GENERATE_ONLY, CLIENTS,
                    "package com.acme; class S { int m() { DTOClientNom local = null; return local == null ? 0 : 1; } }");

            assertThat(result.errors()).isEmpty();
            assertThat(result.registry()).extracting(ProjectionRegistry.Entry::name).containsExactly("DTOClientNom");
        }

        @Test
        @DisplayName("a name used only in a static call, compiled down to bytecode")
        void nameInStaticCall() throws Exception {
            var result = compile(Mode.FULL, CLIENTS,
                    "package com.acme; public class S { public static Object m(Client c) { return DTOClientNom.of(c); } }");

            ClassLoader l = loader(result);
            Object client = l.loadClass("com.acme.Client").getConstructor().newInstance();
            assertThat(l.loadClass("com.acme.S").getMethod("m", client.getClass()).invoke(null, client))
                    .hasToString("DTOClientNom[nom=null]");
        }

        @Test
        @DisplayName("an alias used from a source that never contains 'DTO' is generated from its declaration")
        void aliasUsedWithoutPrefix() throws Exception {
            String declaration = """
                    package com.acme;
                    @dev.sonnymba.vtp.annotations.VtpAlias(name = "Fiche", target = "DTOClientNomPremium")
                    public class Config {}
                    """;
            String usage = "package com.acme; public class S { public static Fiche m(Client c) { return Fiche.of(c); } }";

            var result = compile(Mode.FULL, CLIENTS, declaration, usage);

            ClassLoader l = loader(result);
            assertThat(l.loadClass("com.acme.Fiche").isRecord()).isTrue();
        }

        @Test
        @DisplayName("a name spelt with unicode escapes in a source without the literal text 'DTO'")
        void nameWithUnicodeEscapes() {
            String usage = "package com.acme; class S { \\u0044TOClientNom x; }";
            assertThat(usage).doesNotContain("DTO");

            var result = compile(Mode.GENERATE_ONLY, CLIENTS, usage);

            assertThat(result.errors()).isEmpty();
            assertThat(result.registry()).extracting(ProjectionRegistry.Entry::name).containsExactly("DTOClientNom");
        }

        @Test
        @DisplayName("'DTO...' in a comment or a string only: nothing is generated")
        void prefixOutsideIdentifiers() {
            var result = compile(Mode.GENERATE_ONLY, CLIENTS,
                    "package com.acme; class S { /* DTOClientNom */ String s = \"DTOClientPremium\"; }");

            assertThat(result.errors()).isEmpty();
            assertThat(result.generated()).isEmpty();
        }
    }

    // ------------------------------------------------------------------ several rounds

    /** Writes the given sources in the first round, as Lombok, MapStruct or any other processor might. */
    private static Processor writing(Map<String, String> sources) {
        return new AbstractProcessor() {
            private boolean done;

            @Override
            public Set<String> getSupportedAnnotationTypes() {
                return Set.of("*");
            }

            @Override
            public SourceVersion getSupportedSourceVersion() {
                return SourceVersion.latestSupported();
            }

            @Override
            public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round) {
                if (!done) {
                    done = true;
                    sources.forEach((name, content) -> {
                        try (Writer w = processingEnv.getFiler().createSourceFile(name).openWriter()) {
                            w.write(content);
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                    });
                }
                return false;
            }
        };
    }

    @Nested
    @DisplayName("several processing rounds: per-round caches never hide a projection")
    class Rounds {

        @Test
        @DisplayName("a projection named only in a source generated by another processor is generated in the next round")
        void projectionInAnotherProcessorsOutput() throws Exception {
            var result = compiler.compile(List.of(Source.of(CLIENTS)), Map.of(), Mode.FULL, List.of(), List.of(writing(Map.of(
                    "com.acme.Late", "package com.acme; public class Late { public static Object m(Client c) { return DTOClientNom.of(c); } }"))));

            ClassLoader l = loader(result);
            Object client = l.loadClass("com.acme.Client").getConstructor().newInstance();
            assertThat(l.loadClass("com.acme.Late").getMethod("m", client.getClass()).invoke(null, client))
                    .hasToString("DTOClientNom[nom=null]");
        }

        @Test
        @DisplayName("an entity generated in round 2 is projected, after round 1 introspected another one")
        void entityFromALaterRound() {
            String usage = "package com.acme; class S { DTOClientNom x; }";
            String entity = """
                    package com.acme;
                    @dev.sonnymba.vtp.annotations.VtpEntity
                    public class Fournisseur {
                        private String nom;
                        private Client contact;
                        public String getNom() { return nom; }
                        public Client getContact() { return contact; }
                    }
                    """;
            var result = compiler.compile(List.of(Source.of(CLIENTS), Source.of(usage)), Map.of(), Mode.GENERATE_ONLY, List.of(),
                    List.of(writing(Map.of("com.acme.Fournisseur", entity,
                            "com.acme.Later", "package com.acme; class Later { DTOFournisseurNomContact__nom y; DTOFournisseurContact z; }"))));

            assertThat(result.registry()).extracting(ProjectionRegistry.Entry::name)
                    .containsExactly("DTOClientNom", "DTOFournisseurNomContact__nom");
            // the association is still recognised as an entity: projecting it raw stays an error
            assertThat(vtpErrors(result)).contains("DTOFournisseurContact");
        }
    }

    // ------------------------------------------------------------------ Lombok

    @Nested
    @DisplayName("Lombok entities (@Data / @Getter / @Value), with Lombok before or after VTP on the processor path")
    class LombokEntities {

        private static final String FOURNISSEUR = """
                package com.acme;

                import lombok.AccessLevel;
                import lombok.Data;
                import lombok.Getter;

                @Data
                @dev.sonnymba.vtp.annotations.VtpEntity
                public class Fournisseur {
                    private Long id;
                    private String nom;
                    private boolean actif = true;
                    private Boolean certifie = Boolean.TRUE;
                    @Getter(AccessLevel.NONE)
                    private String noteInterne;
                }
                """;

        private static final String PAYS = """
                package com.acme;
                @lombok.Value
                @dev.sonnymba.vtp.annotations.VtpEntity
                public class Devise {
                    String code;
                    int decimales;
                }
                """;

        private final VtpCompiler lombokCompiler = new VtpCompiler(List.of(
                VtpCompiler.locationOf(VtpEntity.class), VtpCompiler.locationOf(lombok.Data.class)));

        private VtpCompiler.Result compile(boolean lombokFirst, String... sources) throws Exception {
            Processor lombok = (Processor) Class.forName("lombok.launch.AnnotationProcessorHider$AnnotationProcessor")
                    .getConstructor().newInstance();
            List<Processor> none = List.of();
            return lombokCompiler.compile(List.of(sources).stream().map(Source::of).toList(), Map.of(), Mode.FULL,
                    lombokFirst ? List.of(lombok) : none, lombokFirst ? none : List.of(lombok));
        }

        @ParameterizedTest(name = "lombok first = {0}")
        @ValueSource(booleans = {true, false})
        void dataEntity(boolean lombokFirst) throws Exception {
            var result = compile(lombokFirst, FOURNISSEUR, "package com.acme; class S { DTOFournisseurIdNomActifCertifie x; }");

            assertThat(vtpErrors(result)).isEmpty();
            ClassLoader l = loader(result);
            Class<?> type = l.loadClass("com.acme.Fournisseur");
            Object f = type.getConstructor().newInstance();
            type.getMethod("setNom", String.class).invoke(f, "Coopérative de Penja");
            Class<?> dtoType = l.loadClass("com.acme.DTOFournisseurIdNomActifCertifie");
            Object dto = dtoType.getMethod("of", type).invoke(null, f);
            assertThat(dto).hasToString("DTOFournisseurIdNomActifCertifie[id=null, nom=Coopérative de Penja, actif=true, certifie=true]");

            Object created = dtoType.getMethod("toEntity").invoke(dtoType.getConstructors()[0].newInstance(5L, "Oku", false, null));
            assertThat(type.getMethod("getNom").invoke(created)).isEqualTo("Oku");
            assertThat(type.getMethod("getId").invoke(created)).isNull();
        }

        @ParameterizedTest(name = "lombok first = {0}")
        @ValueSource(booleans = {true, false})
        void getterAccessLevelNoneIsRespected(boolean lombokFirst) throws Exception {
            var result = compile(lombokFirst, FOURNISSEUR, "package com.acme; class S { DTOFournisseurNote_interne x; }");

            assertThat(vtpErrors(result)).contains("'noteInterne' of Fournisseur has no public getter");
        }

        @ParameterizedTest(name = "lombok first = {0}")
        @ValueSource(booleans = {true, false})
        void valueEntityHasNoToEntity(boolean lombokFirst) throws Exception {
            var result = compile(lombokFirst, PAYS, "package com.acme; class S { DTODeviseCodeDecimales x; }");

            assertThat(vtpErrors(result)).isEmpty();
            assertThat(result.generatedSource("DTODeviseCodeDecimales")).doesNotContain("toEntity()").doesNotContain("merge(");
            ClassLoader l = loader(result);
            Object eur = l.loadClass("com.acme.Devise").getConstructors()[0].newInstance("XAF", 0);
            Object dto = l.loadClass("com.acme.DTODeviseCodeDecimales").getMethod("of", eur.getClass()).invoke(null, eur);
            assertThat(dto).hasToString("DTODeviseCodeDecimales[code=XAF, decimales=0]");
        }
    }

    // ------------------------------------------------------------------ modules and jars

    @Nested
    @DisplayName("entities compiled in another module (jar or class directory on the classpath)")
    class OtherModules {

        private static final String CLIENT = """
                package com.acme.domain;

                @dev.sonnymba.vtp.annotations.VtpEntity
                public class Client {
                    private String nom;
                    private String ville;
                    @dev.sonnymba.vtp.annotations.VtpSensitive
                    private String scoreCredit;
                    public String getNom() { return nom; }
                    public void setNom(String nom) { this.nom = nom; }
                    public String getVille() { return ville; }
                    public String getScoreCredit() { return scoreCredit; }
                }
                """;

        @TempDir
        Path moduleA;

        /** Module A: the entity and one projection, compiled to class files. */
        private VtpCompiler moduleB() throws IOException {
            var a = compile(Mode.FULL, CLIENT, "package com.acme.domain; class UsageA { DTOClientNom x; }");
            assertThat(a.errors()).isEmpty();
            for (Map.Entry<String, byte[]> c : a.classes().entrySet()) {
                Path file = moduleA.resolve(c.getKey().replace('.', '/') + ".class");
                Files.createDirectories(file.getParent());
                Files.write(file, c.getValue());
            }
            return new VtpCompiler(List.of(moduleA, VtpCompiler.locationOf(VtpEntity.class)));
        }

        private static final String USAGE_B = """
                package com.acme.web;

                import com.acme.domain.*;

                public class ClientController {
                    public DTOClientNom lire(Client c) { return DTOClientNom.of(c); }
                    %s
                }
                """;

        @Test
        @DisplayName("a projection generated by module A is reused by module B, not generated twice")
        void noDuplicateGeneration() throws Exception {
            VtpCompiler b = moduleB();

            var result = b.compile(List.of(Source.of(USAGE_B.formatted(""))), Map.of(), Mode.FULL);
            assertThat(result.problems()).noneMatch(p -> p.message().contains("[VTP]"));
            assertThat(result.errors()).isEmpty();
            assertThat(result.generated()).isEmpty();

            var withPackages = b.compile(List.of(Source.of(USAGE_B.formatted(""))),
                    Map.of(VtpProcessor.OPT_ENTITY_PACKAGES, "com.acme.domain"), Mode.FULL);
            assertThat(withPackages.errors()).isEmpty();
            assertThat(withPackages.generated()).isEmpty();
        }

        @Test
        @DisplayName("new projections of a jar entity need -Avtp.entityPackages; @VtpSensitive survives (CLASS retention)")
        void entityFromAJar() throws Exception {
            VtpCompiler b = moduleB();
            String usage = USAGE_B.formatted("public DTOClientVille ville(Client c) { return DTOClientVille.of(c); }");

            var withoutOption = b.compile(List.of(Source.of(usage)), Map.of(), Mode.GENERATE_ONLY);
            assertThat(withoutOption.generated()).isEmpty();
            assertThat(withoutOption.problems()).anyMatch(p -> p.kind().equals("WARNING")
                    && p.message().contains("DTOClientVille looks like a Virtual Type Projection but no @VtpEntity matches it"));

            var withOption = b.compile(List.of(Source.of(usage)), Map.of(VtpProcessor.OPT_ENTITY_PACKAGES, "com.acme.domain"), Mode.FULL);
            assertThat(withOption.errors()).isEmpty();
            assertThat(withOption.generated()).extracting(VtpCompiler.Generated::qualifiedName).containsExactly("com.acme.domain.DTOClientVille");

            var sensitive = b.compile(List.of(Source.of(USAGE_B.formatted("DTOClientScore_credit s;"))),
                    Map.of(VtpProcessor.OPT_ENTITY_PACKAGES, "com.acme.domain"), Mode.GENERATE_ONLY);
            assertThat(vtpErrors(sensitive)).contains("'scoreCredit' of Client is blacklisted");
        }

        @Test
        @DisplayName("associations to an entity of another module are detected through its class file")
        void associationToAJarEntity() throws Exception {
            VtpCompiler b = moduleB();
            String commande = """
                    package com.acme.vente;
                    @dev.sonnymba.vtp.annotations.VtpEntity
                    public class Commande {
                        private com.acme.domain.Client client;
                        public com.acme.domain.Client getClient() { return client; }
                    }
                    """;
            var raw = b.compile(List.of(Source.of(commande), Source.of("package com.acme.vente; class S { DTOCommandeClient x; }")),
                    Map.of(), Mode.GENERATE_ONLY);
            assertThat(vtpErrors(raw)).contains("association to @VtpEntity Client");

            var flat = b.compile(List.of(Source.of(commande), Source.of("package com.acme.vente; class S { DTOCommandeClient__ville x; }")),
                    Map.of(), Mode.FULL);
            assertThat(flat.errors()).isEmpty();
            assertThat(flat.generatedSource("DTOCommandeClient__ville")).contains("String clientVille");
        }
    }
}
