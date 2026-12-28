# Clean Domain-Driven Design

> **Traduction française** de l'article [Clean Domain-Driven Design](https://medium.com/unil-ci-software-engineering/clean-domain-driven-design-2236f5430a05), publié par George (`@gushakov`) sur Medium le 4 janvier 2022. Le texte et les schémas originaux appartiennent à leur auteur.
>
> Les extraits de code, absents du texte source, sont remplacés par des liens vers le code de ce dépôt. Celui-ci a évolué depuis l'article : les écarts sont signalés par des **notes du traducteur (NdT)**.

## Introduction

Ce billet présente une approche « tranchée » de la construction d'applications avec le DDD et la Clean Architecture. Par « tranchée », j'entends que je vais défendre une manière particulière de traiter plusieurs problèmes bien connus de conception et d'architecture d'une application. Cela ne veut évidemment pas dire que c'est la seule manière correcte de les traiter. C'est toutefois le fruit d'une longue réflexion et de recherches dans le domaine du DDD et de l'architecture. Voici ce qui m'a motivé.

On trouve sur le web de nombreux billets et questions portant sur les concepts centraux du DDD. [En voici un exemple](https://stackoverflow.com/questions/54013963/ddd-approach-where-to-enforce-business-rules-without-aggregate) : une question sur Stack Overflow à propos des agrégats et de la place de la logique métier qui fait respecter des règles couvrant plusieurs agrégats. C'est elle qui m'a donné l'idée du domaine que j'utiliserai tout au long de ce billet et dans mon application d'exemple. Beaucoup de gens semblent avoir du mal à cerner des sujets comme les frontières exactes des agrégats, les racines d'agrégats, la navigation entre entités (à l'intérieur des agrégats), la persistance des agrégats (avec ou sans ORM) et l'endroit où placer la logique des préoccupations et opérations inter-agrégats. Et cela se comprend : ce sont des sujets compliqués, très dépendants de la nature exacte du domaine à modéliser.

D'un autre côté, des évolutions intéressantes en architecture et en conception semblent compléter l'approche DDD. Je pense à des approches comme la Clean Architecture et CQRS. Voici [une discussion très intéressante](https://groups.google.com/g/clean-code-discussion/c/oEFEWq8qdFQ/m/i0gsi3eU5VoJ) sur leurs similitudes et leurs différences. En réfléchissant à tout cela, je me suis demandé si je pouvais trouver une manière relativement simple de combiner les meilleures idées de plusieurs de ces approches, pour montrer comment construire une application robuste, facile à comprendre et à maintenir.

## L'application d'exemple

L'application d'exemple est disponible dans [ce dépôt GitHub](https://github.com/gushakov/cleanddd). Son domaine est très simple et comporte deux entités : `Student` (étudiant) et `Course` (cours). Un étudiant peut s'inscrire à un ou plusieurs cours. Chaque cours garde la trace du nombre d'étudiants qui y sont inscrits, et chaque étudiant garde la trace des cours auxquels il est inscrit. L'application doit évidemment permettre de créer et de modifier un `Course` ou un `Student` indépendamment l'un de l'autre. L'inscription d'un étudiant à un cours, en revanche, doit garantir que le nombre d'inscrits du cours est incrémenté si, et seulement si, l'inscription de l'étudiant a bien été enregistrée.

Même si le domaine est très simple, il permet de se concentrer sur plusieurs questions importantes. Comment modéliser ce domaine en termes d'agrégats et de racines d'agrégats ? Faut-il faire de l'une des entités (par exemple `Course`) la racine de l'agrégat, avec `Student` comme entité dépendante ? Ou l'inverse ? Ou peut-être faut-il un autre agrégat (racine), disons `Enrollment`, qui contiendrait les deux autres ? Où ira la logique d'inscription, c'est-à-dire où et comment faire respecter notre règle métier sur le nombre d'étudiants inscrits à un cours ?

## Déplacer l'attention du DDD vers le paradigme Clean

L'approche que je défends demande de déplacer globalement l'attention des entités, au sens purement DDD, vers les cas d'utilisation (*Use Cases*) tels que les décrit Robert C. Martin dans son [article](https://blog.cleancoder.com/uncle-bob/2012/08/13/the-clean-architecture.html) très connu.

![Passer de l'approche DDD à la Clean Architecture](https://miro.medium.com/v2/resize:fit:1400/1*L6vWOc-n77wAiC2MUjAorg.png)

*Déplacer l'attention des « entités » vers les « cas d'utilisation »*

Dans un [article](https://medium.com/swlh/the-domain-driven-designs-missing-pattern-319bf16dad91) très intéressant, Carmine Ingaldi présente les services de domaine comme un « pattern manquant » du DDD. Je suis tout à fait d'accord avec sa thèse principale, et j'ajouterais que ce sont justement les cas d'utilisation qui font le mieux ressortir cette fonctionnalité « manquante » des services de domaine. À mon avis, les cas d'utilisation diffèrent légèrement des services de domaine : ils délimitent un scénario métier précis à l'aide d'une nomenclature explicite et ciblée. Mais l'essence d'un service de domaine ou d'un cas d'utilisation reste la même : introduire un petit morceau de logique métier inter-agrégats, de nature intrinsèquement procédurale.

J'ai découvert récemment que [Sandro Mancuso](https://www.codurance.com/publications/author/sandro-mancuso) défend beaucoup d'idées similaires dans ses travaux sur l'« Outside-In Design » et l'« Interaction Driven Design ». J'encourage vivement le lecteur à consulter certaines de ses publications et présentations.

Revenons à notre exemple : au lieu de chercher s'il faut modéliser un, deux ou trois agrégats distincts, nous nous concentrons sur les cas d'utilisation possibles de notre application. Nous devons pouvoir créer un `Course`, créer un `Student`, et associer un étudiant à un cours de manière persistante. Mais commençons par le commencement, en regardant la persistance.

## Pas de relations n-aires entre agrégats

Si vous regardez comment `Student` et `Course` sont modélisés, vous verrez que `Student` possède un ensemble d'identifiants des cours auxquels il est inscrit.

→ Code : [`Student`](../src/main/java/com/github/cleanddd/core/model/student/Student.java), qui stocke un ensemble d'identifiants de cours.

Bien sûr, c'est simplement l'application d'une bonne pratique bien connue : ne référencer les agrégats liés (les racines d'agrégats) que par leur identifiant. Mais ce n'est pas tout. Si nous regardons maintenant comment l'entité `Student` est persistée, nous voyons que l'entité JPA correspondante ne déclare pas non plus de relation avec l'entité JPA correspondant au modèle `Course`.

→ Code : [`StudentEntity`](../src/main/java/com/github/cleanddd/infrastructure/adapter/db/student/StudentEntity.java), l'entité JPA, qui utilise `ElementCollection` pour stocker l'ensemble des identifiants de cours.

Voici le diagramme entité-relation dans mon fidèle [DBeaver](https://dbeaver.io/).

![Diagramme entité-relation](https://miro.medium.com/v2/resize:fit:1282/1*voEy8i5Bg5O1KvhyIjl71w.png)

*Diagramme entité-relation de la couche de persistance*

L'idée est d'éviter un graphe compliqué d'objets du modèle de domaine, qui aboutirait inévitablement à une toile d'araignée de relations `OneToMany` et `ManyToOne` sur les entités JPA correspondantes, ce qui compliquerait à son tour les opérations de l'ORM. Mieux vaut faire quelque chose de similaire à ce qui a toujours fonctionné dans le monde CQRS. Dans un [article fondateur](https://udidahan.com/2009/12/09/clarified-cqrs/), Udi Dahan attire l'attention sur un point intéressant. (Ce qui suit paraphrase ses propos.) Dans la section intitulée « Whither the domain model? », il fait remarquer que le modèle côté écriture (commande) n'a pas vraiment besoin d'autant de relations compliquées entre agrégats puisque, si l'on suit CQRS, ce modèle ne sera jamais interrogé. Ce sont en effet les projections, ou modèles côté lecture, dénormalisées et taillées sur mesure pour les besoins d'une interface particulière, qui seront interrogées directement.

Cela nous donne l'idée (également utilisée par Sandro Mancuso avec ses chemins « fast-track » pour les requêtes) de séparer les opérations de persistance en deux parties. **Pour toutes les opérations C(r)UD sur le modèle, y compris éventuellement les recherches simples d'entités individuelles, nous utiliserons l'ORM, en faisant correspondre les entités JPA aux agrégats du modèle. Mais pour les requêtes impliquant deux agrégats ou plus, nous utiliserons de simples requêtes JDBC, avec des « JOIN » faits directement en SQL et des résultats communiqués au presenter via des DTO dédiés (nous y reviendrons).**

![Approche de la persistance inspirée de CQRS](https://miro.medium.com/v2/resize:fit:1400/1*nJXktGLm59lFBXuYW1sjUw.png)

*Approche de la persistance inspirée de CQRS*

Les points importants sont les suivants. Premièrement, la granularité des agrégats du modèle est la plus fine possible : chaque agrégat regroupe une seule entité et quelques objets-valeurs. Les relations entre agrégats sont modélisées par des collections de pointeurs (identifiants) vers d'autres agrégats. Deuxièmement, l'application utilise l'ORM pour persister chaque agrégat individuellement, dans l'ordre prescrit par chaque cas d'utilisation. Troisièmement, lorsqu'on a besoin d'une information impliquant deux agrégats liés ou plus, une requête SQL directe est envoyée à la base de données ; elle joint les résultats et retourne un DTO spécialisé, là encore conçu spécifiquement pour le cas d'utilisation concerné.

Vous pouvez suivre les deux chemins différents que prend l'application d'exemple, selon que l'on exécute les cas d'utilisation `createStudent`, `createCourse` et `enroll` (chemin « commande » du schéma ci-dessus) ou le cas d'utilisation `findEnrollmentsForStudent` (chemin « requête »).

## Des cas d'utilisation pour la logique inter-agrégats, avec délimitation transactionnelle

Voyons maintenant comment faire respecter la règle inter-agrégats qui exige que les états de `Student` et de `Course` soient mis à jour ensemble, ou pas du tout. Comme je l'ai déjà mentionné, cette logique est implémentée dans un cas d'utilisation.

→ Code : [`EnrollStudentUseCase`](../src/main/java/com/github/cleanddd/core/usecase/enrollstudent/EnrollStudentUseCase.java), le cas d'utilisation d'inscription d'un étudiant.

Vous voyez comment le cas d'utilisation `enroll` orchestre la logique métier inter-agrégats en exécutant successivement des méthodes publiques sur `Student` (pour ajouter un nouvel identifiant de cours à l'ensemble de ceux auxquels l'étudiant est inscrit) et sur `Course` (pour incrémenter le nombre d'étudiants inscrits). Le cas d'utilisation persiste aussi les entités `Student` et `Course` après l'exécution réussie de ces méthodes publiques.

Remarquez l'annotation `javax.transaction.Transactional` sur le cas d'utilisation, elle est très importante. Si l'une des méthodes exécutées sur l'une des entités échoue de manière imprévue, elle garantit que l'état des agrégats revient à un état cohérent. C'est aussi le rôle du presenter d'annuler toute transaction active en cas d'erreur (gérée).

> **NdT :** ce paragraphe ne correspond plus au code actuel. Le cas d'utilisation n'utilise plus d'annotation : il délimite lui-même sa transaction via le port [`TransactionOperationsOutputPort`](../src/main/java/com/github/cleanddd/core/port/transaction/TransactionOperationsOutputPort.java). Le presenter n'annule plus de transaction : le succès est présenté après le commit et les erreurs hors transaction.

Il est très important de comprendre que s'appuyer sur les cas d'utilisation pour orchestrer la logique inter-agrégats, comme dans cet exemple, apporte des avantages considérables.

- Contrairement aux services de domaine, les cas d'utilisation peuvent employer n'importe quel port de sortie pour toute opération requise par la logique métier. C'est particulièrement utile pour obtenir des entités depuis la couche de persistance. D'une certaine façon, les cas d'utilisation du paradigme Clean combinent les services applicatifs et les services de domaine au sens classique du DDD.
- Le cas d'utilisation est de nature procédurale, mais très centré sur le besoin métier à traiter. Le code en devient plus compréhensible. Les cas d'utilisation portent aussi le nom de scénarios métier très précis.
- Nous contrôlons entièrement la séquence exacte des méthodes à exécuter dans chaque cas d'utilisation.
- La délimitation transactionnelle au niveau du cas d'utilisation garantit que l'état des agrégats reste cohérent en cas d'erreur ou d'exception.
- Conformément aux principes de l'architecture Ports et Adaptateurs (Clean), les cas d'utilisation sont très faciles à tester.

## DTO, objets-valeurs et entités immuables

Le Domain-Driven Design préconise un usage intensif de patterns tactiques tels que les objets-valeurs (*Value Objects*) et les entités. C'est bien le cas dans notre application. De plus, je pense que les cas d'utilisation de type « requête » devraient soit travailler directement avec les DTO retournés par la couche de persistance, soit convertir ces DTO en objets-valeurs. En effet, ces objets représentent plusieurs attributs d'agrégats liés, destinés à être utilisés dans la couche d'interface utilisateur pour un scénario métier très précis. Dans notre exemple, le cas d'utilisation qui liste toutes les inscriptions d'un étudiant donné manipule l'objet-valeur [`Enrollment`](../src/main/java/com/github/cleanddd/core/model/enrollment/Enrollment.java), converti à partir d'une ligne du résultat de la requête JDBC (DTO) : [`EnrollmentRow`](../src/main/java/com/github/cleanddd/infrastructure/adapter/db/enrollment/EnrollmentRow.java).

Une autre idée que je défends est de rendre les entités du domaine immuables. Voici comment y parvenir pour l'entité `Course`.

→ Code : [`Course`](../src/main/java/com/github/cleanddd/core/model/course/Course.java). Une entité du domaine peut aussi être immuable.

Remarquez que la méthode `enrollStudent` ne modifie pas l'instance existante de `Course`, mais retourne une nouvelle instance dont le nombre d'étudiants est augmenté de un. Remarquez aussi l'objet privé `Builder` (Lombok), bien pratique, qui permet de créer rapidement une copie d'une instance existante en ne mettant à jour qu'un attribut particulier.

**L'idée principale derrière les entités immuables est de pouvoir les passer de la couche des cas d'utilisation aux couches externes, par exemple à la passerelle de persistance ou au presenter, sans craindre que des opérations sur ces instances n'affectent la logique métier exécutée dans le cas d'utilisation.**

## Conclusion

En résumé, ce billet défend une manière particulière de construire des applications en mélangeant plusieurs paradigmes. L'approche est illustrée par l'exemple [disponible ici](https://github.com/gushakov/cleanddd). En voici les points principaux :

- Le DDD sert à modéliser les entités du domaine, qui encapsulent les invariants internes aux agrégats (validateurs dans les constructeurs).
- Les cas d'utilisation (issus de la Clean Architecture) servent à orchestrer la logique métier inter-agrégats de manière compréhensible et ciblée.
- La délimitation transactionnelle au niveau des cas d'utilisation permet de faire respecter les règles inter-agrégats.
- Une approche empruntée au paradigme CQRS permet d'utiliser efficacement l'ORM pour les opérations C(r)UD des cas d'utilisation de type « commande », tandis que de simples requêtes JDBC (avec des « JOIN » SQL) servent aux cas d'utilisation de type « requête » nécessitant l'accès à plusieurs agrégats liés.

## Références

1. [GitHub, cleanddd](https://github.com/gushakov/cleanddd), application d'exemple
2. [The Clean Architecture](https://blog.cleancoder.com/uncle-bob/2012/08/13/the-clean-architecture.html), par Robert C. Martin
3. [DDD/CQRS vs Clean Architecture](https://groups.google.com/g/clean-code-discussion/c/oEFEWq8qdFQ/m/i0gsi3eU5VoJ), discussion
4. [The Domain Driven Design's Missing Pattern](https://medium.com/swlh/the-domain-driven-designs-missing-pattern-319bf16dad91), par Carmine Ingaldi
5. [Sandro Mancuso](https://www.codurance.com/publications/author/sandro-mancuso), plusieurs de ses publications et présentations
6. [Clarified CQRS](https://udidahan.com/2009/12/09/clarified-cqrs/), par Udi Dahan
