<p align="center">
  <img src="docs/logo.svg" alt="VTP - Virtual Type Projections" width="180">
</p>

<h1 align="center">VTP — Virtual Type Projections</h1>

<p align="center">
  <a href=".github/workflows/ci.yml"><img alt="CI" src="https://img.shields.io/badge/CI-GitHub%20Actions-0b5d4e"></a>
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-f2a33a">
  <img alt="Spring Boot 3.5" src="https://img.shields.io/badge/Spring%20Boot-3.5.7-0e7c66">
  <img alt="MIT" src="https://img.shields.io/badge/license-MIT-14181f">
</p>

<p align="center"><img src="docs/screenshot.png" alt="Landing page" width="900"></p>

## FR

**VTP est un processeur d'annotations Java 21 qui génère des DTO immuables à partir de leur seul nom.** Écrivez
`DTOProduitPrix_achatNom` dans une signature de méthode : le compilateur analyse l'arbre syntaxique, vérifie que
`prixAchat` et `nom` existent dans l'entité `Produit`, refuse les champs sensibles, puis génère une seule fois un
`record` Java avec les méthodes `of()`, `ofAll()`, `toEntity()` et `merge()`. Pas de fichier DTO, pas de mapper,
pas de Lombok, aucune dépendance à l'exécution. Le dépôt contient le processeur, un exemple en Java pur et une
vitrine Spring Boot avec un **playground live** qui exécute le vrai processeur pendant la frappe.

> Projet personnel issu d'une spécification technique (« Projections de types virtuelles »). Toutes les données de
> démonstration sont fictives.

### Fonctionnalités

| Fonctionnalité | Détail |
|---|---|
| DTO déclarés par leur nom | Convention `DTO[Entité][Champs]` ; l'underscore sépare les mots d'un champ composé : `Prix_achat` → `prixAchat`. Plus long préfixe d'entité (`LigneCommande` avant `Commande`). |
| Validation en temps réel (IDE) | Le processeur parcourt l'AST javac (API `Trees`) : signatures, génériques, variables locales, appels statiques. Champ inconnu → **erreur positionnée sur l'identifiant** avec suggestion (« Did you mean 'Prix_vente'? »), affichée par IntelliJ, Eclipse ou VS Code à la compilation incrémentale ; le playground la souligne en direct. |
| Méthodes générées | `of(entité)`, `of(Optional)`, `ofAll(Iterable)`, `toEntity()` (nouvelle entité), `merge(entité)` (mise à jour ciblée, `null` ignorés par défaut). |
| Liste noire à la compilation | `password`, `motDePasse`, `token`, `secret`, `apiKey`, `privateKey`, `pin`, `cvv`… (mots camelCase entiers) + `@VtpSensitive` + option `-Avtp.blacklist=…` → **échec de compilation**. |
| Merge assaini | `id`, `uuid`, `version`, `createdAt`, `dateCreation`, `createdBy`… et `@VtpProtected` ne sont jamais écrits par `toEntity()` / `merge()`. |
| Alias locaux | `@VtpAlias(name = "ProduitCatalogue", target = "DTOProduit…")`, l'équivalent Java de `using ShortDTO = …;`. |
| Registre unique | Chaque projection est générée une seule fois ; la même projection sous un autre nom (ordre différent, alias) est signalée. Index écrit dans `META-INF/vtp/projections.idx`. |
| Contraintes Bean Validation | Les annotations `jakarta.validation.constraints.*` des champs de l'entité sont copiées sur les composants du record (`@Valid` fonctionne directement). |

### Architecture

```mermaid
flowchart LR
    subgraph Compile["Compilation (javac / IDE)"]
        SRC["Code source<br/>DTOProduitNomPrix_vente"] --> P["VtpProcessor"]
        P --> AST["Scan AST<br/>(Trees API)"]
        AST --> PN["ProjectionName<br/>entité + champs"]
        PN --> SEC["SecurityPolicy<br/>liste noire / protégés"]
        SEC --> REG["ProjectionRegistry<br/>une génération"]
        REG --> GEN["RecordGenerator<br/>record + of/toEntity/merge"]
        GEN -->|round n+1| BC["Bytecode"]
        REG --> IDX["META-INF/vtp/projections.idx"]
    end
    subgraph Runtime["Vitrine Spring Boot :8109"]
        L["Landing /"] --- PG["Playground<br/>/api/playground/compile"]
        PG -->|javac -proc:only en mémoire| P2["VtpProcessor"]
        API["/api/produits<br/>projections générées"] --- R["/api/registry"]
    end
```

```
plugin-ide-vtp/
├── vtp-annotations/   @VtpEntity, @VtpSensitive, @VtpProtected, @VtpAlias (rétention SOURCE)
├── vtp-processor/     VtpProcessor, ProjectionName, SecurityPolicy, ProjectionRegistry,
│                      RecordGenerator, tooling/VtpCompiler (javac en mémoire) + tests
├── vtp-sample/        exemple Java pur (Client, Commande, LigneCommande) + tests
├── vtp-showcase/      Spring Boot : landing, playground, API catalogue, OpenAPI + tests
├── docs/              logo.svg, logo.png, captures
├── Dockerfile, docker-compose.yml, .env.example
└── .github/workflows/ci.yml
```

### Stack

| Composant | Version |
|---|---|
| Java (records, pattern matching, sealed) | 21 |
| Annotation processing (JSR 269) + API Compiler Tree (`com.sun.source`) | JDK 21 |
| Spring Boot (web, validation, actuator) | 3.5.7 |
| springdoc-openapi (Swagger UI) | 2.8.13 |
| JUnit 5 / AssertJ / Mockito / MockMvc | via Spring Boot 3.5.7 |
| Maven (wrapper) | 3.9.12 |
| Front-end | HTML/CSS/JS statiques servis par Spring Boot (aucun build Node) |
| Docker | `eclipse-temurin:21-jdk` (javac requis par le playground) |

### Prérequis

- JDK 21 (un **JDK**, pas un JRE : le playground utilise `javax.tools.JavaCompiler`)
- Docker + Docker Compose (optionnel)
- Maven n'est pas nécessaire : `./mvnw` le télécharge

### Lancer en local

**Avec Docker Compose (tout-en-un)**

```bash
git clone https://github.com/<votre-compte>/plugin-ide-vtp.git
cd plugin-ide-vtp
docker compose up --build        # sans plugin buildx : COMPOSE_BAKE=false docker compose up --build
```

Ouvrez http://localhost:8109 — landing, [playground](http://localhost:8109/playground.html),
[Swagger UI](http://localhost:8109/swagger-ui.html). Arrêt : `docker compose down -v`.

**Mode développement**

```bash
./mvnw install -DskipTests                       # construit le processeur avant la vitrine
cd vtp-showcase
../mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Aucun compte n'est nécessaire : la démo est en accès direct. Le catalogue fictif (8 produits du Cameroun et du
Québec) est créé en mémoire au démarrage. Le front-end est statique (`vtp-showcase/src/main/resources/static`),
il n'y a pas de serveur de dev Node séparé.

**Utiliser le processeur dans votre projet**

```xml
<dependency>
  <groupId>dev.sonnymba.vtp</groupId>
  <artifactId>vtp-annotations</artifactId>
  <version>1.0.0</version>
  <scope>provided</scope>
</dependency>
<!-- maven-compiler-plugin -->
<annotationProcessorPaths>
  <path>
    <groupId>dev.sonnymba.vtp</groupId>
    <artifactId>vtp-processor</artifactId>
    <version>1.0.0</version>
  </path>
</annotationProcessorPaths>
```

```java
@VtpEntity
public class Produit { private Long id; private String nom; private BigDecimal prixAchat; /* getters/setters */ }

public class CatalogueService {
    public DTOProduitPrix_achatNom lire(long id) {
        return DTOProduitPrix_achatNom.of(repository.findById(id));   // record généré à la compilation
    }
}
```

Dans IntelliJ IDEA : *Settings › Build › Compiler › Annotation Processors › Enable annotation processing* ; les
erreurs VTP apparaissent sur l'identifiant à chaque build incrémental.

### Tests

```bash
./mvnw verify                 # tous les modules
./mvnw -pl vtp-processor test # processeur seul
```

- `vtp-processor` : tests unitaires (parseur, politique de sécurité, registre, générateur) et tests
  **de bout en bout** qui compilent du code avec le vrai javac en mémoire puis exécutent le bytecode généré.
- `vtp-sample` : les records générés dans un vrai build Maven (of, alias, toEntity, merge, registre).
- `vtp-showcase` : `@WebMvcTest` + Mockito (contrôleur, validation, erreurs RFC 9457), service, dépôt en mémoire,
  playground, contexte complet (`@SpringBootTest` : landing, OpenAPI, santé).

### Configuration

| Variable | Défaut | Rôle |
|---|---|---|
| `PORT` | `8109` | Port HTTP de la vitrine |
| `VTP_PORT` | `8109` | Port hôte publié par docker compose |
| `VTP_DEMO_SEED` | `true` | Charge le catalogue fictif |
| `VTP_PLAYGROUND_MAX_SOURCE_CHARS` | `20000` | Taille max. d'une source collée |
| `VTP_PLAYGROUND_MAX_CONCURRENT` | `2` | Compilations simultanées |
| `VTP_PLAYGROUND_TIMEOUT` | `10s` | Durée max. d'une compilation |
| `JAVA_OPTS` | `-Xmx384m -XX:+UseSerialGC` | Options JVM du conteneur |

Options du processeur (`-A…`) : `vtp.blacklist`, `vtp.protected`, `vtp.mergeNulls`, `vtp.entityPackages`,
`vtp.duplicates=warn`.

### API

Swagger UI : http://localhost:8109/swagger-ui.html — OpenAPI : `/v3/api-docs`.

| Méthode | Chemin | Projection |
|---|---|---|
| GET | `/api/produits?categorie=` | `ProduitCatalogue` (alias) |
| GET | `/api/produits/{id}` | `ProduitDetail` (alias) |
| GET | `/api/produits/{id}/etiquette` | `DTOProduitNomPrix_vente` |
| POST | `/api/produits` | `ProduitCreation.toEntity()` — 201, 400, 409 |
| PATCH | `/api/produits/{id}` | `DTOProduitDescriptionPrix_venteStock.merge()` |
| DELETE | `/api/produits/{id}` | — 204 / 404 |
| GET | `/api/registry` | registre de compilation de l'application |
| POST | `/api/playground/compile` | exécute le processeur (javac `-proc:only`, en mémoire) |
| GET | `/api/playground/presets` | exemples prêts à l'emploi |

Sécurité du playground : seul le processeur VTP est chargé, javac tourne en `-proc:only` (aucun bytecode),
le code soumis n'est jamais chargé ni exécuté ; taille, concurrence et durée sont limitées.

### Contribuer

Voir [CONTRIBUTING.md](CONTRIBUTING.md) : fork, branche `feat/…` ou `fix/…`, Conventional Commits,
`./mvnw verify` avant toute PR.

### Licence

[MIT](LICENSE) © 2026 Sonny MBA

<p align="center"><img src="docs/screenshot-app.png" alt="Playground" width="900"></p>

## EN

**VTP is a Java 21 annotation processor that generates immutable DTOs from their name alone.** Write
`DTOProduitPrix_achatNom` in a method signature: the compiler walks the syntax tree, checks that `prixAchat` and
`nom` exist on the `Produit` entity, rejects sensitive fields, then generates — exactly once — a Java `record` with
`of()`, `ofAll()`, `toEntity()` and `merge()`. No DTO file, no mapper, no Lombok, no runtime dependency. The
repository ships the processor, a plain-Java sample and a Spring Boot showcase with a **live playground** that runs
the real processor as you type.

> Personal project derived from a technical specification ("Virtual Type Projections"). All demo data is fictional.

### Features

| Feature | Details |
|---|---|
| DTOs declared by name | `DTO[Entity][Fields]` convention; the underscore joins the words of a compound field: `Prix_achat` → `prixAchat`. Longest entity prefix wins. |
| Real-time validation (IDE) | The processor scans the javac AST (`Trees` API): signatures, generics, locals, static calls. Unknown field → **error on the exact identifier** with a suggestion, shown by IntelliJ/Eclipse/VS Code on incremental builds and underlined live in the playground. |
| Generated methods | `of(entity)`, `of(Optional)`, `ofAll(Iterable)`, `toEntity()`, `merge(entity)` (targeted update, nulls skipped by default). |
| Compile-time blacklist | `password`, `motDePasse`, `token`, `secret`, `apiKey`… + `@VtpSensitive` + `-Avtp.blacklist=…` → **build failure**. |
| Sanitised merge | `id`, `version`, `createdAt`, `dateCreation`, `createdBy`… and `@VtpProtected` are never written. |
| Local aliases | `@VtpAlias(name, target)`, Java's take on `using ShortDTO = …;`. |
| Single registry | Each projection is generated once; the same projection under another name is reported. Index in `META-INF/vtp/projections.idx`. |
| Bean Validation | `jakarta.validation.constraints.*` annotations of the entity are copied onto the record components. |

### Architecture

See the Mermaid diagram and project tree in the FR section. Modules: `vtp-annotations` (SOURCE-retention
annotations), `vtp-processor` (processor + in-memory `VtpCompiler`), `vtp-sample` (framework-free usage),
`vtp-showcase` (Spring Boot landing, playground and catalogue API).

### Stack

Java 21 · JSR 269 annotation processing + Compiler Tree API · Spring Boot 3.5.7 · springdoc-openapi 2.8.13 ·
JUnit 5, AssertJ, Mockito, MockMvc · Maven 3.9.12 wrapper · static HTML/CSS/JS front-end · Docker
`eclipse-temurin:21-jdk`.

### Prerequisites

JDK 21 (a JDK, not a JRE), optionally Docker + Docker Compose. `./mvnw` downloads Maven.

### Run locally

```bash
docker compose up --build        # no buildx plugin? COMPOSE_BAKE=false docker compose up --build
# http://localhost:8109  (landing) · /playground.html · /swagger-ui.html
docker compose down -v
```

Dev mode:

```bash
./mvnw install -DskipTests
cd vtp-showcase && ../mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

No account needed: direct access. The fictional catalogue is seeded in memory at start-up.

### Tests

`./mvnw verify` runs everything: processor unit tests and end-to-end tests compiling code with the real javac in
memory and executing the generated bytecode, the sample build, and the showcase web-layer, service, repository,
playground and full-context tests.

### Configuration

Same variables as the FR table: `PORT`, `VTP_PORT`, `VTP_DEMO_SEED`, `VTP_PLAYGROUND_MAX_SOURCE_CHARS`,
`VTP_PLAYGROUND_MAX_CONCURRENT`, `VTP_PLAYGROUND_TIMEOUT`, `JAVA_OPTS`. Processor options: `vtp.blacklist`,
`vtp.protected`, `vtp.mergeNulls`, `vtp.entityPackages`, `vtp.duplicates=warn`.

### API overview

Swagger UI at http://localhost:8109/swagger-ui.html. Catalogue endpoints under `/api/produits` (list, detail, price
tag, create 201/400/409, PATCH merge, delete), `/api/registry`, `/api/playground/compile` and
`/api/playground/presets`. Errors are RFC 9457 `application/problem+json`.

### Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md): fork, `feat/…` / `fix/…` branches, Conventional Commits, run
`./mvnw verify` before opening a PR.

### License

[MIT](LICENSE) © 2026 Sonny MBA
