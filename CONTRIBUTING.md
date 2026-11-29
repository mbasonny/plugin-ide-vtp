# Contribuer / Contributing

Merci de votre intérêt pour VTP ! / Thanks for your interest in VTP!

## Démarrer / Getting started

1. Forkez le dépôt puis clonez votre fork / Fork the repository and clone your fork.
2. Prérequis / Prerequisites: JDK 21, Docker (optional). Maven is provided by `./mvnw`.
3. Vérifiez que tout passe / Check that everything is green:

   ```bash
   ./mvnw verify
   ```

## Branches

| Type | Exemple / Example |
|------|-------------------|
| Fonctionnalité / feature | `feat/alias-across-modules` |
| Correctif / fix | `fix/merge-primitive-fields` |
| Documentation | `docs/readme-options` |
| Maintenance | `chore/upgrade-spring-boot` |

Partez toujours de `main` à jour / Always branch from an up-to-date `main`.

## Commits

Nous suivons [Conventional Commits](https://www.conventionalcommits.org/) / We follow Conventional Commits:

```
feat(processor): support record entities as projection sources
fix(showcase): keep playground diagnostics in sync with the editor
docs: document the vtp.entityPackages option
```

## Pull requests

- Ajoutez ou mettez à jour les tests (JUnit 5, AssertJ, MockMvc) / Add or update tests.
- Lancez `./mvnw verify` avant d'ouvrir la PR / Run `./mvnw verify` before opening the PR.
- Une PR = un sujet ; décrivez le *pourquoi* / One topic per PR; explain the *why*.
- Aucune donnée réelle ni secret dans le code ou les tests / No real data or secrets in code or tests.
- La CI GitHub Actions doit être verte / The GitHub Actions CI must be green.

## Signaler un problème / Reporting issues

Ouvrez une issue avec : version de Java, extrait de code minimal (entité + usage), diagnostic obtenu et attendu.
Open an issue with: Java version, minimal snippet (entity + usage), actual and expected diagnostics.
