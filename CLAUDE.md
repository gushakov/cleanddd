# CLAUDE.md

Ce fichier guide Claude Code (claude.ai/code) lorsqu'il travaille dans ce dépôt.

## Projet

Application d'exemple combinant Clean Architecture (hexagonale) et DDD, sur le thème de l'inscription d'étudiants à des cours. Elle illustre [cet article](https://medium.com/@gushakov/2236f5430a05) (traduit dans `docs/clean-domain-driven-design.md`) : la clarté pédagogique prime. Les commentaires « Point of interest » font partie de la démonstration, il faut les conserver.

Java 17, Spring Boot 2.7 (donc `javax.*`, pas `jakarta.*`), Maven (via le wrapper `./mvnw`), Lombok, PostgreSQL.

## Commandes

```bash
docker-compose up -d                         # PostgreSQL, requis pour lancer l'application
./mvnw spring-boot:run                       # Swagger UI : http://localhost:8080/swagger-ui/index.html
./mvnw test                                  # tests unitaires et ArchUnit, sans Docker
./mvnw verify                                # + tests d'intégration *IT (Cucumber et Testcontainers), Docker requis
./mvnw verify -Dit.test=CucumberIT           # une seule classe d'intégration
./mvnw test -Dtest=EnrollStudentUseCaseTest  # une seule classe
./mvnw test -Dtest='ModelTest#testStudentIsImmutable'  # une seule méthode
```

Les scénarios Cucumber sont en français dans `src/test/resources/features`, leurs étapes dans `integration/cucumber`. Rapport : `target/cucumber-report.html`. Tous les tests d'intégration partagent le conteneur PostgreSQL d'`AbstractPostgresIntegrationTest` et vident les tables avant chaque test.

La CI GitHub (`.github/workflows/ci.yml`) lance `./mvnw verify` sur chaque pull request et sur `main`.

Le schéma est géré par Liquibase en SQL (`src/main/resources/db/changelog/db.changelog.sql`), appliqué au démarrage ; Hibernate ne fait que le vérifier (`ddl-auto=validate`). Pour le faire évoluer, ajouter un changeset à la fin de ce fichier et adapter l'entité JPA. Ne jamais modifier un changeset déjà appliqué : sa somme de contrôle bloquerait le démarrage.

## Architecture

Deux racines sous `com.github.cleanddd` :

- `core` : modèle (`model`), ports de sortie (`port`), cas d'utilisation (`usecase`). Ne dépend que de lui-même, du JDK, de `javax`, de Lombok et de SLF4J. **Aucun import Spring** : `HexagonalArchitectureTest` (ArchUnit) fait échouer le build sinon.
- `infrastructure` : adaptateurs web, base de données et transaction, plus la configuration Spring.

### Déroulement d'une requête

Le flux n'est pas celui d'un contrôleur Spring classique :

1. Le contrôleur récupère le cas d'utilisation par `appContext.getBean(...)` et appelle une méthode de l'`InputPort`. Tout retourne `void`.
2. Le cas d'utilisation, bean de portée requête, est assemblé à la main dans `UseCaseConfig` avec un presenter lié à la `HttpServletResponse` courante.
3. Il présente lui-même son résultat via le `PresenterOutputPort`, qui écrit le JSON directement dans la réponse HTTP.

### Transactions

Le cas d'utilisation délimite lui-même ses transactions via `TransactionOperationsOutputPort`, jamais avec `@Transactional` dans `core`. Structure à reproduire :

```java
try {
    txOps.doInTransaction(() -> {
        // chargement, logique métier, persistance
        txOps.doAfterCommit(() -> presenter.presentResultat(...));
    });
} catch (Exception e) {
    presenter.presentError(e);
}
```

Les succès sont présentés après le commit, pour qu'une erreur de présentation n'annule pas la transaction. Les erreurs sont présentées hors transaction. Pour une lecture seule : `doInTransaction(true, ...)`.

### Modèle et persistance

- Les agrégats `Course` et `Student` sont immuables : une opération métier retourne une nouvelle instance. Leur constructeur valide les invariants et lève `InvalidDomainEntityError`.
- `Course` porte une `version` (verrouillage optimiste) : la conserver dans toute copie de l'agrégat et dans `DbMapper`, sinon Hibernate prend le cours pour un nouveau.
- Le titre d'un cours et le nom d'un étudiant sont uniques en base (contraintes Liquibase).
- `Student` référence les cours par identifiant uniquement. La table `enrollment` est l'`@ElementCollection` de `StudentEntity`, sans entité JPA propre.
- `PersistenceGateway` implémente le port de persistance ; `DbMapper` convertit entre entités JPA et modèle, qui ne doivent pas se mélanger.
- La lecture des inscriptions passe par du SQL direct (`EnrollmentRow.SQL`), pas par JPA.
- Les erreurs métier et techniques héritent de `GenericEnrollmentError`. `AbstractRestPresenter` répond 400 pour `InvalidDomainEntityError` et `InvalidInputError` (entrée obligatoire absente), 404 pour `EntityDoesNotExistError`, 409 pour un conflit entre transactions concurrentes, 500 pour le reste.

## Pièges connus

- Spring journalise sans les propager les exceptions levées dans `doAfterCommit` : le `catch` du cas d'utilisation ne les voit pas.
- `EnrollStudentUseCaseTest` ne simule pas `doInTransaction(boolean, ...)` : ajouter ce mock avant de tester un cas en lecture seule, sinon le runnable n'est jamais exécuté.
- `lombok.config` recopie `@Qualifier` sur les constructeurs générés ; l'injection du `TransactionTemplate` en lecture seule en dépend.
