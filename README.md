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
| Relations (JPA) | `Client__nom` aplatit une association (null-safe), `@VtpAlias(nested = …)` projette une association en record imbriqué ou en `List`. Copier une entité liée telle quelle est une **erreur de compilation**. |

### Relations (associations JPA)

Une association est reconnue **par son type** : un champ dont le type est une autre `@VtpEntity` (équivalent
d'un `@ManyToOne` / `@OneToOne`), ou une `List`/`Set`/`Collection` d'une `@VtpEntity` (`@OneToMany` /
`@ManyToMany`). Aucune dépendance JPA n'est nécessaire.

**Aplatir avec `__`.** Le double underscore traverse une association to-one ou un objet valeur
(`@Embeddable`, record, enum) ; plusieurs niveaux sont permis.

```java
DTOCommandeNumeroClient__nomClient__adresse__ville   // numero, clientNom, clientAdresseVille

// code généré, null-safe à chaque niveau (les primitifs deviennent Integer, Boolean...) :
source.getClient() == null ? null : source.getClient().getNom()
```

Après `__`, un champ composé garde l'underscore simple : `Client__date_naissance` → `clientDateNaissance`.

**Imbriquer avec `nested`.** Une association to-one devient un record imbriqué, une collection une
`List` remplie par `ofAll()` :

```java
@VtpAlias(name = "CommandeDetail", target = "DTOCommandeNumeroStatutClientLignes",
          nested = {"client=DTOClientNomVille", "lignes=DTOLigneCommandeDesignationQuantitePrix_unitaire"})
public class CommandeService {
    public CommandeDetail detail(Commande c) { return CommandeDetail.of(c); }
}
// record CommandeDetail(String numero, StatutCommande statut, DTOClientNomVille client,
//                       List<DTOLigneCommandeDesignationQuantitePrix_unitaire> lignes)
```

Les noms imbriqués sont des noms canoniques `DTO…` (pas des alias) : l'imbrication a **un niveau**, ce qui
rend les cycles (`Commande → lignes → commande`) impossibles à exprimer. Pour aller plus loin, aplatissez
dans le nom imbriqué : `lignes=DTOLigneCommandeQuantiteProduit__nom`.

**Relation brute = erreur.** `DTOCommandeNumeroClient` ne compile pas :

```
[VTP] DTOCommandeNumeroClient: Field 'client' of Commande is an association to @VtpEntity Client: copying the
entity would leak all its fields, trigger lazy loading and loop in JSON. Flatten it with 'Client__nom'
(component clientNom) or nest a projection: @VtpAlias(name = "...", target = "DTOCommandeNumeroClient",
nested = "client=DTOClientNom")
```

**Sécurité.** La liste noire s'applique à travers la navigation (`Client__mot_de_passe` → erreur) et dans les
projections imbriquées. Une `Map`, un tableau ou un `Optional` d'entités est refusé.

**`toEntity()` / `merge()`** n'écrivent **jamais** une association ni un champ aplati : seuls les champs simples
de l'entité racine sont écrits (hors champs protégés). Pour rattacher un client, faites-le explicitement
(`commande.setClient(em.getReference(Client.class, id))`).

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
├── vtp-annotations/   @VtpEntity, @VtpSensitive, @VtpProtected (rétention CLASS), @VtpAlias (SOURCE)
├── vtp-processor/     VtpProcessor, ProjectionName, SecurityPolicy, ProjectionRegistry,
│                      RecordGenerator, tooling/VtpCompiler (javac en mémoire) + tests
├── vtp-sample/        exemple Java pur (Client, Commande, LigneCommande) + tests
├── vtp-showcase/      Spring Boot : landing, playground, API catalogue, OpenAPI + tests
├── bench/             mesures de performance reproductibles (hors ./mvnw verify)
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
git clone https://github.com/mbasonny/plugin-ide-vtp.git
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

- `vtp-processor` (133 tests) : tests unitaires (parseur, politique de sécurité, registre, générateur) et tests
  **de bout en bout** qui compilent du code avec le vrai javac en mémoire puis exécutent le bytecode généré :
  relations, cas limites (héritage générique, records, `Optional`, accents, Lombok avant/après VTP, entités
  d'un autre module).
- `vtp-sample` (15 tests) : les records générés dans un vrai build Maven (of, alias, toEntity, merge, relations,
  registre).
- `vtp-showcase` (36 tests) : `@WebMvcTest` + Mockito (contrôleur, validation, erreurs RFC 9457), service, dépôt en
  mémoire, playground, sérialisation Jackson (`@JsonTest`), contexte complet (`@SpringBootTest` : landing, OpenAPI,
  santé).

### Performances

Mesuré sur cette machine (8 CPU, 15 Gio, partagée avec d'autres builds), javac 21 en JVM froide ; méthode,
scripts et réserves dans [bench/README.md](bench/README.md). Base synthétique : 50 entités, 200 projections.

Mesures refaites le 29/11/2026 avant et après l'optimisation du processeur, avec le même script : 3 séries de
7 builds par version, en alternance, machine chargée (charge moyenne 4 à 7). Médiane des 3 séries ; l'écart avec
les records écrits à la main est calculé dans chaque série (variantes entrelacées), puis on en prend la médiane.

| Build complet (médianes) | VTP avant | VTP après | Mêmes records écrits à la main | « Replay » (plancher) | MapStruct 1.6.3 |
|---|---|---|---|---|---|
| Temps réel | 5,74 s | 4,81 s | 4,26 s / 4,15 s | 5,16 s / 4,80 s | 6,44 s / 6,08 s |
| CPU user+sys | 22,0 s | 18,3 s | 16,8 s / 16,8 s | 20,0 s / 17,1 s | 25,6 s / 24,5 s |
| RSS max de javac | 186 Mio | 183 Mio | 164 Mio / 167 Mio | 179 Mio / 181 Mio | 198 Mio / 199 Mio |
| **Écart VTP − main** (réel / CPU) | **+1,39 s / +5,2 s (+29 %)** | **+1,08 s / +3,3 s (+23 %)** | | | |

(Deux valeurs : séries « avant » / séries « après ». « Replay » est un processeur qui se contente de réécrire les
200 records générés par VTP, sans rien analyser : le coût minimal de tout processeur qui génère ces fichiers.)

- **Coût du processeur** : l'optimisation (modèles d'entités introspectés une fois par round au lieu d'une fois
  par projection, accesseurs indexés par nom, noms candidats testés une fois par `Name` javac sans regex,
  recherches sur le classpath mises en cache, records générés non re-parcourus) réduit d'environ un tiers le
  travail propre du processeur : 1 095 → 743 ms de CPU du thread principal en JVM froide (−32 %), 285 → 256 ms
  à chaud (`bench/proctime`). De bout en bout, l'écart avec les records écrits à la main passe de +29 % à +23 % de
  CPU, mais les écarts par série (+1,5 à +6,4 s) varient plus que le gain. **L'objectif de moins de 5 % n'est pas
  atteint**, et la division par deux de l'écart n'est pas démontrée à ce niveau de bruit. La raison : le
  processeur « replay » coûte déjà l'essentiel de l'écart, car javac fait un second round de traitement (toutes
  les unités de compilation sont ré-entrées) et analyse les nouveaux fichiers. Cette part est inhérente à toute
  génération de code ; VTP lui-même ne représente plus qu'environ 1,6 s de CPU au-dessus de ce plancher (2,4 s
  avant). MapStruct reste plus cher que VTP sur cette base, tout en générant moins (pas de `toEntity`/`merge`).
  Premières mesures publiées (machine moins chargée) : 4,56 s / 17,4 s de CPU pour VTP contre 3,80 s / 14,4 s à
  la main (+0,8 s, +3 s de CPU). Détails : [bench/README.md](bench/README.md).
- **Incrémental** : Maven recompile le module entier dans tous les cas. Sous Gradle, VTP force la recompilation
  du module (≈ 4,8 s ici), alors que du code écrit à la main n'en recompilerait qu'une partie (≈ 1 s).
- **Exécution** : le bytecode de `of()` généré est **identique** instruction par instruction (19 instructions,
  `javap -c`) à celui de la version écrite à la main. Le microbenchmark (5 forks, machine chargée) donne des
  médianes de 8,3 ns (VTP), 8,3 ns (main) et 9,9 ns (MapStruct) par `of()` + `hashCode()`, et de 14,8 / 14,1 /
  11,7 µs pour `ofAll()` sur 1 000 entités : l'écart entre forks (±30 %) dépasse l'écart entre variantes.
- **Rien à l'exécution** : le jar de `vtp-sample` contient 0 classe VTP. Avec seulement les classes compilées
  sur le classpath, `VtpEntity` et `VtpProcessor` sont introuvables et les records fonctionnent. MapStruct, lui,
  a besoin de son jar à l'exécution (`Mappers.getMapper`).
- **Code à écrire** (`vtp-sample`) : 7 fichiers et 187 lignes de code avec VTP, contre 16 fichiers et 615 lignes
  pour l'équivalent écrit à la main (les 9 records générés font 428 lignes). Le processeur fait 1 558 lignes
  (11 fichiers, 966 avant le support des relations), avec une complexité cyclomatique moyenne d'environ 3,5 par
  méthode (21 au maximum) ; jar de 91 Kio, utilisé à la compilation seulement.

### Limites connues

| Sujet | Comportement |
|---|---|
| IDE avant le premier build | Le type `DTO…` est rouge (« cannot resolve symbol ») tant qu'aucun build n'a tourné : VTP est un processeur d'annotations, pas un plugin IDE. Après un build (IntelliJ : *Enable annotation processing*), le record existe et l'autocomplétion fonctionne. |
| Eclipse (JDT) | L'API `Trees` de javac n'existe pas : seules les signatures (champs, paramètres, retours) sont analysées, pas les variables locales. |
| Gradle incrémental | Pas de `META-INF/gradle/incremental.annotation.processors` : VTP lit tout l'AST (API `Trees`, que Gradle masque aux processeurs incrémentaux) et un record dépend de l'entité **et** des fichiers qui le nomment. Gradle recompile donc tout le module à chaque changement (correct, plus lent). Maven recompile toujours le module entier, avec ou sans VTP. |
| Entités d'un autre module/jar | Les projections déjà générées par le module de l'entité sont **réutilisées** (pas de doublon). Une nouvelle projection d'une entité d'un jar demande `-Avtp.entityPackages=…` ; `@VtpEntity`/`@VtpSensitive` ont une rétention CLASS pour que la détection et la liste noire survivent dans le jar. Deux modules qui génèrent la même nouvelle projection produisent deux classes identiques. Le record est généré dans le package de l'entité : incompatible avec un package scellé par JPMS (`module-info`). |
| Lombok | `@Getter`, `@Setter`, `@Data`, `@Value` (champ ou classe, `AccessLevel`) fonctionnent, que Lombok tourne avant ou après VTP (testé avec Lombok 1.18.38). Non pris en charge : `@Accessors(fluent/prefix)`, conventions modifiées par `lombok.config`, entités sans constructeur sans argument (pas de `toEntity()`). |
| Copies superficielles | Les collections de valeurs, tableaux et objets valeur projetés tels quels sont partagés par référence (pas de copie défensive). Aplatissez (`Adresse__ville`) pour n'exposer que des scalaires. |
| Lazy loading | `of()` appelle les getters : un champ aplati ou imbriqué charge l'association. Appelez `of()` dans la transaction (ou `JOIN FETCH` / `@EntityGraph`), comme pour tout mapper. Les entités ne sont plus jamais copiées brutes. |
| Imbrication | Un niveau, noms canoniques uniquement ; `Map`/tableau/`Optional` d'entités refusés ; pas d'écriture des associations (pas de résolution `__id` → référence). |
| Nommage | Le plus long nom d'entité gagne (`DTOClientPremiumNom` vise `ClientPremium`, réordonnez : `DTOClientNomPremium`). Un champ composé exige l'underscore (`Nom_complet` ; `NomComplet` = deux champs, l'erreur le signale). Un nom de plus de 255 octets (limite des systèmes de fichiers) est refusé avec une invitation à déclarer un alias. Entités : classes de premier niveau (pas de classes imbriquées). |
| Spring Data | `of(Optional)` et `ofAll(Iterable)` prennent directement les retours de `findById` / `findAll`. Utiliser un record VTP comme type de retour d'une requête dérivée (projection par classe) n'est pas testé ici. |
| javac 21 | Recompiler à la main dans un répertoire de sortie qui contient encore le `.class` d'un record généré fait planter javac ([JDK-8337745](https://bugs.openjdk.org/browse/JDK-8337745)), avec **tout** processeur qui génère des records. Maven et Gradle nettoient avant de recompiler : non concernés. |

Fonctionne et est testé : héritage (y compris `@MappedSuperclass` générique `BaseEntity<ID>`), enums, getters
`isX()` (`boolean`, `Boolean`, champ `isX`), types génériques (`List<String>`, `Map`), tableaux, getters
`Optional<T>` (déballés), entités `record` (accesseurs, ni `toEntity()` ni `merge()`), identifiants accentués
(`DTOÉlèvePrénom`), même projection dans un autre ordre (doublon signalé), sérialisation Jackson aller-retour.

### VTP, Lombok ou MapStruct ?

- **Lombok** réduit le code des classes que vous écrivez (getters, builders) mais ne crée pas de DTO. Il est
  complémentaire de VTP : des entités `@Data` sont des sources VTP valides.
- **MapStruct** génère l'implémentation de mappers que vous déclarez, entre des DTO que vous écrivez. Il gère
  les renommages, conversions, valeurs calculées et mappings complexes, et c'est un outil mûr. Il demande plus de
  code (DTO + interface) et un jar à l'exécution (`Mappers.getMapper`).
- **VTP** ne demande que le nom du type : la sémantique est fixe (mêmes noms, mêmes types, sous-ensemble de
  l'entité), avec des garde-fous de sécurité à la compilation. Pas de renommage, de conversion ni de champ calculé :
  pour cela, utilisez MapStruct ou écrivez le record. VTP sert les nombreuses vues de lecture/écriture qui ne sont
  que des sous-ensembles de l'entité.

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
| Relations (JPA) | `Client__nom` flattens an association (null-safe), `@VtpAlias(nested = …)` maps it to a nested record or a `List`. Copying a related entity raw is a **compile error**. |

### Relations (JPA associations)

Associations are detected **by type**: a field whose type is another `@VtpEntity` (like `@ManyToOne` /
`@OneToOne`), or a `List`/`Set`/`Collection` of one (`@OneToMany` / `@ManyToMany`). No JPA dependency needed.

- **Flatten with `__`** through to-one associations and value objects, several levels deep:
  `DTOCommandeNumeroClient__nomClient__adresse__ville` gives `numero`, `clientNom`, `clientAdresseVille`,
  read as `source.getClient() == null ? null : source.getClient().getNom()` (primitives are boxed).
  After `__`, compound fields keep the single underscore: `Client__date_naissance`.
- **Nest with `nested`**: a to-one association becomes a nested record, a collection a `List` filled by
  `ofAll()`:

  ```java
  @VtpAlias(name = "CommandeDetail", target = "DTOCommandeNumeroStatutClientLignes",
            nested = {"client=DTOClientNomVille", "lignes=DTOLigneCommandeDesignationQuantitePrix_unitaire"})
  ```

  Nested names are canonical `DTO…` names, not aliases: nesting is one level deep, so cycles cannot be
  expressed. Go deeper by flattening inside the nested name (`DTOLigneCommandeQuantiteProduit__nom`).
- **Raw relations fail the build**: `DTOCommandeNumeroClient` reports that copying the entity would leak its
  fields, trigger lazy loading and loop in JSON, and suggests `Client__nom` or the `nested` declaration.
- **Security**: the blacklist applies through navigation (`Client__mot_de_passe` fails) and inside nested
  projections. Entities inside a `Map`, an array or an `Optional` are rejected.
- **`toEntity()` / `merge()` never write associations or flattened fields**: only the plain fields of the root
  entity are written (protected ones excluded). Attach associations yourself
  (`commande.setClient(em.getReference(Client.class, id))`).

### Architecture

See the Mermaid diagram and project tree in the FR section. Modules: `vtp-annotations` (CLASS-retention markers,
no runtime dependency), `vtp-processor` (processor + in-memory `VtpCompiler`), `vtp-sample` (framework-free usage),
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

`./mvnw verify` runs everything: `vtp-processor` (133 tests: unit tests and end-to-end tests compiling code with
the real javac in memory and executing the generated bytecode, including relations and edge cases such as Lombok
before/after VTP and entities from another module), `vtp-sample` (15 tests, a real Maven build) and
`vtp-showcase` (36 tests: web layer, service, repository, playground, Jackson `@JsonTest`, full context).

### Performance

Measured on this machine (8 CPUs, 15 GiB, shared with other builds), cold-JVM javac 21; method, scripts and
caveats in [bench/README.md](bench/README.md). Synthetic code base: 50 entities, 200 projections.

Measured again on 2026-11-29 before and after the processor optimisation, with the same script: 3 series of
7 builds per version, alternated, loaded machine (load average 4 to 7). Median of the 3 series; the gap with
hand-written records is computed inside each series (variants interleaved), then its median is taken.

| Full build (medians) | VTP before | VTP after | Same records written by hand | "Replay" (floor) | MapStruct 1.6.3 |
|---|---|---|---|---|---|
| Wall time | 5.74 s | 4.81 s | 4.26 s / 4.15 s | 5.16 s / 4.80 s | 6.44 s / 6.08 s |
| user+sys CPU | 22.0 s | 18.3 s | 16.8 s / 16.8 s | 20.0 s / 17.1 s | 25.6 s / 24.5 s |
| javac peak RSS | 186 MiB | 183 MiB | 164 MiB / 167 MiB | 179 MiB / 181 MiB | 198 MiB / 199 MiB |
| **VTP - hand-written gap** (wall / CPU) | **+1.39 s / +5.2 s (+29%)** | **+1.08 s / +3.3 s (+23%)** | | | |

(Two values: "before" series / "after" series. "Replay" is a processor that only writes back the 200 records VTP
generated, without analysing anything: the minimum cost of any processor generating these files.)

- **Processor cost**: the optimisation (entity models introspected once per round instead of once per
  projection, accessors indexed by name, candidate names checked once per javac `Name` without a regex,
  classpath lookups cached, generated records not scanned again) cuts the processor's own work by about a
  third: 1,095 -> 743 ms of main-thread CPU in a cold JVM (-32%), 285 -> 256 ms warm (`bench/proctime`). End to
  end, the CPU gap with hand-written records goes from +29% to +23%, but the per-series gaps (+1.5 to +6.4 s)
  vary more than the gain. **The < 5% target is not reached**, and halving the gap is not demonstrated at this
  noise level. The reason: the "replay" processor already costs most of the gap, because javac then runs a
  second processing round (every compilation unit is entered again) and parses the new files. That part comes
  with any code generation; VTP itself now adds about 1.6 s of CPU above that floor (2.4 s before). MapStruct
  still costs more than VTP on this code base while generating less (no `toEntity`/`merge`). First published
  figures (less loaded machine): 4.56 s / 17.4 s CPU for VTP against 3.80 s / 14.4 s by hand (+0.8 s, +3 s CPU).
  Details in [bench/README.md](bench/README.md).
- **Incremental**: Maven recompiles the whole module in every case. Under Gradle, VTP forces a module
  recompilation (about 4.8 s here), where hand-written code would recompile only part of it (about 1 s).
- **Runtime**: the generated `of()` bytecode is **identical**, instruction for instruction, to the hand-written
  one (19 instructions, `javap -c`). The microbenchmark (5 forks, loaded machine) gives medians of 8.3 ns (VTP),
  8.3 ns (hand-written) and 9.9 ns (MapStruct) per `of()` + `hashCode()`, and 14.8 / 14.1 / 11.7 µs for `ofAll()`
  over 1,000 entities. The spread between forks (±30%) is larger than the differences between variants.
- **Nothing at runtime**: the `vtp-sample` jar contains 0 VTP classes. With only the compiled classes on the
  classpath, `VtpEntity` and `VtpProcessor` cannot be loaded and the records work. MapStruct needs its jar at
  runtime (`Mappers.getMapper`).
- **Code to write** (`vtp-sample`): 7 files and 187 code lines with VTP, against 16 files and 615 lines for the
  hand-written equivalent (the 9 generated records are 428 lines). The processor is 1,558 lines (11 files, 966
  before relation support), with a mean cyclomatic complexity of about 3.5 per method (21 at most); its 91 KiB
  jar is used at compile time only.

### Known limitations

| Topic | Behaviour |
|---|---|
| IDE before the first build | `DTO…` types are red ("cannot resolve symbol") until a build runs: VTP is an annotation processor, not an IDE plugin. After one build (IntelliJ: *Enable annotation processing*) the record exists and completion works. |
| Eclipse (JDT) | No javac `Trees` API: only signatures (fields, parameters, return types) are scanned, not local variables. |
| Gradle incremental | No `META-INF/gradle/incremental.annotation.processors`: VTP reads the whole AST (`Trees`, hidden by Gradle from incremental processors) and a record depends on the entity **and** on every file naming it, so Gradle recompiles the whole module on each change (correct, slower). Maven always recompiles the whole module, with or without VTP. |
| Entities from another module/jar | Projections already generated by the entity's module are **reused** (no duplicate class). A new projection of a jar entity needs `-Avtp.entityPackages=…`; `@VtpEntity`/`@VtpSensitive` have CLASS retention so that detection and the blacklist survive in the jar. Two modules generating the same new projection produce two identical classes. Records go to the entity's package: not compatible with a JPMS-sealed package. |
| Lombok | `@Getter`, `@Setter`, `@Data`, `@Value` (field or class, `AccessLevel`) work whether Lombok runs before or after VTP (tested with Lombok 1.18.38). Not supported: `@Accessors(fluent/prefix)`, accessor settings from `lombok.config`, entities without a no-arg constructor (no `toEntity()`). |
| Shallow copies | Value collections, arrays and value objects projected as-is are shared by reference (no defensive copy). Flatten (`Adresse__ville`) to expose scalars only. |
| Lazy loading | `of()` calls getters: a flattened or nested field loads the association. Call `of()` inside the transaction (or `JOIN FETCH` / `@EntityGraph`), as with any mapper. Entities are never copied raw any more. |
| Nesting | One level, canonical names only; `Map`/array/`Optional` of entities rejected; associations are never written (no `__id` to reference resolution). |
| Naming | The longest entity name wins (`DTOClientPremiumNom` targets `ClientPremium`; reorder: `DTOClientNomPremium`). Compound fields need the underscore (`Nom_complet`; `NomComplet` means two fields, and the error says so). Names above 255 bytes (file-system limit) are rejected with a hint to declare an alias. Entities must be top-level classes. |
| Spring Data | `of(Optional)` and `ofAll(Iterable)` take `findById` / `findAll` results directly. Using a VTP record as the return type of a derived query (class-based projection) is not tested here. |
| javac 21 | Recompiling by hand into an output directory that still holds the `.class` of a generated record crashes javac ([JDK-8337745](https://bugs.openjdk.org/browse/JDK-8337745)), with **any** record-generating processor. Maven and Gradle clean before recompiling and are not affected. |

Works and is tested: inheritance (including a generic `@MappedSuperclass` `BaseEntity<ID>`), enums, `isX()`
getters (`boolean`, `Boolean`, `isX` fields), generic types (`List<String>`, `Map`), arrays, `Optional<T>` getters
(unwrapped), `record` entities (accessors, no `toEntity()`/`merge()`), accented identifiers (`DTOÉlèvePrénom`),
the same projection in another order (reported as a duplicate), Jackson round trip.

### VTP vs Lombok vs MapStruct

- **Lombok** trims the classes you write (getters, builders) but creates no DTO. It complements VTP: `@Data`
  entities are valid VTP sources.
- **MapStruct** generates the implementation of mappers you declare, between DTOs you write. It handles renames,
  conversions, computed values and complex mappings, and it is mature. It takes more code (DTO + interface) and a
  runtime jar (`Mappers.getMapper`).
- **VTP** needs only the type name. Its semantics are fixed (same names, same types, a subset of the entity), with
  compile-time security guardrails. There are no renames, conversions or computed fields: use MapStruct or write
  the record for those. VTP covers the many read/write views that are plain subsets of an entity.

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
