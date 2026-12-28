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
