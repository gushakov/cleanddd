# language: fr
Fonctionnalité: Inscription des étudiants aux cours

  Contexte:
    Etant donné un cours "Algèbre"
    Et un étudiant "Brad Pitt"

  Scénario: Inscrire un étudiant à un cours
    Quand j'inscris "Brad Pitt" au cours "Algèbre"
    Alors la réponse a le statut 200
    Et "Brad Pitt" est inscrit aux cours suivants :
      | Algèbre |
    Et le cours "Algèbre" compte 1 étudiant

  Scénario: Une double inscription n'est comptée qu'une fois
    Quand j'inscris "Brad Pitt" au cours "Algèbre"
    Et j'inscris "Brad Pitt" au cours "Algèbre"
    Alors la réponse a le statut 200
    Et le cours "Algèbre" compte 1 étudiant

  Scénario: Une inscription à un cours inexistant est entièrement annulée
    Quand j'inscris "Brad Pitt" à un cours inexistant
    Alors la réponse a le statut 404
    Et la réponse contient une erreur
    Et aucune inscription n'est enregistrée

  Scénario: Un cours ne peut pas être créé deux fois
    Quand je crée le cours "Algèbre"
    Alors la réponse a le statut 200
    Et la réponse indique que le cours existe déjà

  Scénario: Des inscriptions simultanées ne faussent pas le nombre d'étudiants
    Quand 8 étudiants s'inscrivent en même temps au cours "Algèbre"
    Alors chaque inscription est soit acceptée, soit refusée pour conflit
    Et le cours "Algèbre" compte autant d'étudiants que d'inscriptions acceptées

  Scénario: Un cours sans titre est refusé
    Quand je crée le cours " "
    Alors la réponse a le statut 400
    Et la réponse contient une erreur

  Scénario: Un étudiant sans nom est refusé
    Quand je crée l'étudiant " "
    Alors la réponse a le statut 400
    Et la réponse contient une erreur

  Plan du scénario: Un titre ou un nom ne dépasse pas 255 caractères
    Quand je crée <objet> compte <longueur> caractères
    Alors la réponse a le statut <statut>

    Exemples:
      | objet                     | longueur | statut |
      | un cours dont le titre    | 255      | 200    |
      | un cours dont le titre    | 256      | 400    |
      | un étudiant dont le nom   | 255      | 200    |
      | un étudiant dont le nom   | 256      | 400    |

  Plan du scénario: Un identifiant absent est refusé
    Quand j'envoie à "<chemin>" la requête '<requête>'
    Alors la réponse a le statut 400
    Et la réponse contient une erreur

    Exemples:
      | chemin       | requête          |
      | /enroll      | {"courseId": 1}  |
      | /enroll      | {"studentId": 1} |
      | /enrollments | {}               |
