# Clean DDD

Application d'exemple combinant **Clean Architecture** (ports et adaptateurs) et **Domain-Driven Design**, sur le thème de l'inscription d'étudiants à des cours.

Elle illustre l'article [Clean Domain-Driven Design](https://medium.com/@gushakov/2236f5430a05) de George Ushakov ([traduction française](docs/clean-domain-driven-design.md)). Le projet d'origine est [gushakov/cleanddd](https://github.com/gushakov/cleanddd).

Java 17 · Spring Boot 2.7 · PostgreSQL · Liquibase · Cucumber · Testcontainers

## Architecture

Le cœur (`core`) contient le métier et ne connaît ni Spring, ni la base de données, ni le web. Il définit des **ports** (interfaces), que l'infrastructure implémente avec des **adaptateurs**. Un test ArchUnit vérifie que `core` ne dépend jamais d'`infrastructure`.

```mermaid
flowchart LR
    client(["Client HTTP"])
    controller["EnrollStudentController"]

    subgraph core["core : aucune dépendance à Spring"]
        inputPort{{"EnrollStudentInputPort"}}
        useCase["EnrollStudentUseCase"]
        model["Modèle : Student, Course,<br/>EnrollResult, Enrollment"]
        presenterPort{{"EnrollStudentPresenterOutputPort"}}
        txPort{{"TransactionOperationsOutputPort"}}
        dbPort{{"PersistenceOperationsOutputPort"}}
    end

    subgraph infra["infrastructure : adaptateurs de sortie"]
        presenter["EnrollStudentPresenter"]
        txAdapter["SpringTransactionAdapter"]
        gateway["PersistenceGateway"]
    end

    response(["Réponse HTTP en JSON"])
    db[("PostgreSQL")]

    client --> controller --> inputPort
    inputPort -.-> useCase
    useCase --> model
    useCase --> presenterPort
    useCase --> txPort
    useCase --> dbPort
    presenterPort -.-> presenter
    txPort -.-> txAdapter
    dbPort -.-> gateway
    presenter --> response
    txAdapter -- "commit ou rollback" --> db
    gateway -- "agrégats : JPA<br/>recherches : SQL direct" --> db
```

Les hexagones sont les ports. Les flèches pleines sont des appels, les flèches en pointillés mènent d'un port à son implémentation. Le contrôleur fait lui aussi partie de l'infrastructure.

## Déroulement d'une inscription

Le contrôleur ne retourne rien : c'est le cas d'utilisation qui pilote la transaction, puis demande au presenter d'écrire la réponse HTTP.

```mermaid
sequenceDiagram
    actor Client
    participant C as Contrôleur
    participant U as Cas d'utilisation
    participant T as Transactions
    participant P as Persistance
    participant R as Presenter

    Client->>C: POST /enroll
    C->>U: enroll(courseId, studentId)
    U->>T: doInTransaction(...)
    activate T
    T->>P: obtainStudentById(studentId)
    P-->>T: Student
    Note over T: student.enrollInCourse(courseId)

    opt L'étudiant n'était pas encore inscrit
        T->>P: persist(student)
        T->>P: obtainCourseById(courseId)
        P-->>T: Course
        Note over T: course.enrollStudent()
        T->>P: persist(course)
    end

    alt Commit réussi
        T->>R: doAfterCommit : présenter le succès
        R-->>Client: 200 + résultat en JSON
        T-->>U: fin
        deactivate T
    else Erreur : la transaction est annulée
        T-->>U: exception
        U->>R: presentError(e)
        R-->>Client: 400, 404, 409 ou 500
    end
```

- **Le succès est présenté après le commit :** une erreur de présentation ne peut pas annuler l'inscription.
- **L'étudiant et le cours sont mis à jour ensemble ou pas du tout.**
- **Les agrégats sont immuables :** chaque opération métier retourne une nouvelle instance.
- **Les inscriptions simultanées sont détectées** grâce à la version du cours (verrouillage optimiste) : la perdante reçoit un 409.

## Modèle de données

```mermaid
erDiagram
    student ||--o{ enrollment : "s'inscrit"
    course ||--o{ enrollment : "accueille"
    student {
        integer id PK
        varchar full_name UK
    }
    course {
        integer id PK
        varchar title UK
        integer number_of_students
        integer version "verrouillage optimiste"
    }
    enrollment {
        integer student_id FK
        integer course_id FK
    }
```

Le schéma est géré par Liquibase, en SQL : [`db.changelog.sql`](src/main/resources/db/changelog/db.changelog.sql).

## API

| Requête | Corps | Effet |
|---|---|---|
| `POST /create-course` | `{"title": "Algèbre"}` | Crée un cours |
| `POST /create-student` | `{"fullName": "Brad Pitt"}` | Crée un étudiant |
| `POST /enroll` | `{"courseId": 1, "studentId": 2}` | Inscrit un étudiant à un cours |
| `POST /enrollments` | `{"studentId": 2}` | Liste les inscriptions d'un étudiant |

| Erreur | Cas |
|---|---|
| 400 | Titre ou nom vide ou de plus de 255 caractères, identifiant absent |
| 404 | Cours ou étudiant introuvable lors d'une inscription |
| 409 | Conflit avec une requête simultanée |
| 500 | Erreur technique |

Créer un cours ou un étudiant qui existe déjà renvoie un statut 200 avec `"existsAlready": true`.

## Démarrage

Il faut Java 17 et Docker.

```bash
docker-compose up -d       # démarre PostgreSQL
./mvnw spring-boot:run     # démarre l'application
```

Swagger UI est alors disponible sur http://localhost:8080/swagger-ui/index.html.

## Tests

```bash
./mvnw test       # tests unitaires et d'architecture, sans Docker
./mvnw verify     # + scénarios Cucumber et tests d'intégration sur un vrai PostgreSQL
```

Les scénarios Cucumber sont écrits en français dans [`src/test/resources/features`](src/test/resources/features). La [CI GitHub](.github/workflows/ci.yml) lance `./mvnw verify` sur chaque pull request.

## Références

1. [Question Stack Overflow : où faire respecter les règles métier sans agrégat ?](https://stackoverflow.com/questions/54013963/ddd-approach-where-to-enforce-business-rules-without-aggregate), qui porte aussi sur un domaine universitaire
2. [Annuler une transaction manuellement avec Spring](https://stackoverflow.com/a/23502214)
3. [Baeldung : ignorer les champs nuls avec Jackson](https://www.baeldung.com/jackson-ignore-null-fields)
