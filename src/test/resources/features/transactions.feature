# language: fr
Fonctionnalité: Délimitation des transactions
  Un cas d'utilisation contrôle lui-même ses transactions : il peut les annuler
  et différer des actions après leur validation ou leur annulation.

  Scénario: Une transaction réussie est validée
    Quand une transaction crée le cours "Algèbre"
    Alors le cours "Algèbre" est enregistré
    Et seule l'action "après commit" est exécutée
    Et aucune erreur n'est levée

  Scénario: Une annulation explicite ne laisse aucune trace en base
    Quand une transaction crée le cours "Algèbre" puis demande son annulation
    Alors le cours "Algèbre" n'est pas enregistré
    Et seule l'action "après annulation" est exécutée
    Et aucune erreur n'est levée

  Scénario: Une transaction avec résultat peut aussi être annulée
    Quand une transaction avec résultat crée le cours "Algèbre" puis demande son annulation
    Alors le cours "Algèbre" n'est pas enregistré
    Et seule l'action "après annulation" est exécutée
    Et aucune erreur n'est levée

  Scénario: Une annulation imbriquée annule toute la transaction englobante
    Quand une transaction crée le cours "Algèbre" et une transaction imbriquée demande l'annulation
    Alors le cours "Algèbre" n'est pas enregistré
    Et seule l'action "après annulation" est exécutée
    Et aucune erreur n'est levée

  Scénario: Une exception annule la transaction
    Quand une transaction crée le cours "Algèbre" puis échoue
    Alors le cours "Algèbre" n'est pas enregistré
    Et seule l'action "après annulation" est exécutée
    Et une erreur est levée

  Scénario: Une annulation n'affecte pas la transaction suivante
    Quand une transaction crée le cours "Algèbre" puis demande son annulation
    Et une transaction crée le cours "Biologie"
    Alors le cours "Algèbre" n'est pas enregistré
    Et le cours "Biologie" est enregistré

  Scénario: Hors transaction, seule l'action après commit est exécutée
    Quand les actions différées sont enregistrées hors transaction
    Alors seule l'action "après commit" est exécutée
