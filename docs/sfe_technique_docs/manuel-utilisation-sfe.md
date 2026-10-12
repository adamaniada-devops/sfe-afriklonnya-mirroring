# Manuel d’utilisation — SFE Afrik Lonnya

**Version du document :** 1.0  
**Date de validation éditoriale :** À renseigner  
**Public visé :** caissiers, agents de facturation, gestionnaires et administrateurs

> Ce manuel décrit l’application telle qu’elle est présentée dans le dépôt du projet. Les menus accessibles et les opérations possibles dépendent du profil, des permissions, du paramétrage et de l’état de la licence. Ce document ne constitue ni une attestation d’homologation ni un avis fiscal.

## 1. Présentation

Le SFE Afrik Lonnya est une application de gestion et de facturation destinée aux entreprises. Selon les droits accordés, elle permet notamment de gérer les clients, articles et services, points de vente, factures, groupes de TVA et de prélèvement, mouvements de stock, configurations MCF, licences, rapports et journal électronique.

Une facture peut être préparée, puis soumise à la certification MCF. Le téléchargement du PDF de facture est prévu pour une facture certifiée ou marquée comme duplicata. Les rapports X, A et Z sont générés dans le module Rapports et peuvent être téléchargés en PDF.

## 2. Avant de commencer

Vérifier auprès de l’administrateur que :

- l’adresse de l’application et les identifiants vous ont été communiqués ;
- votre compte est actif et rattaché au bon profil/contribuable ;
- votre profil possède les permissions nécessaires ;
- une licence valide est disponible pour l’organisation ;
- les renseignements de l’entreprise, le point de vente, les clients, les articles et les groupes de taxe utiles sont paramétrés ;
- le MCF est installé/configuré et joignable si vous devez certifier des factures.

Si l’application affiche un refus d’accès, une erreur de licence ou un MCF indisponible, ne cherchez pas à contourner le contrôle : contactez l’administrateur et conservez le message affiché.

## 3. Connexion et navigation

1. Ouvrir l’URL de l’application dans un navigateur pris en charge.
2. Sur **Connexion**, saisir l’identifiant autorisé (nom d’utilisateur, adresse e-mail ou téléphone) et le mot de passe.
3. Après connexion, ouvrir le module voulu depuis le tableau de bord. Les cartes visibles dépendent des permissions de votre compte.
4. Pour quitter, utiliser la commande de déconnexion de l’application.

Les pages courantes comprennent :

| Module | Utilisation habituelle |
|---|---|
| Facturation | Rechercher, créer, modifier avant certification, certifier et télécharger les factures admissibles |
| Articles / Services | Référencer les produits et services proposés |
| Fichier Clients | Créer et retrouver les clients |
| Groupes TVA / Prélèvement | Consulter et gérer les paramètres de taxation autorisés |
| Points de vente / Contribuable | Consulter ou administrer les informations de l’entreprise |
| Mouvements de stock | Enregistrer ou consulter les mouvements d’articles |
| Certification MCF | Consulter l’état et les rapports disponibles du MCF |
| Rapports | Générer X, A ou Z et télécharger les rapports |
| Journal électronique | Consulter les événements et demander la vérification de la chaîne |
| Utilisateurs, profils, permissions, licences | Administration réservée aux comptes autorisés |

## 4. Préparer les données commerciales

Avant la facturation, s’assurer que le client et les articles sont correctement référencés.

1. Ouvrir **Fichier Clients** et rechercher le client avant de le créer afin d’éviter les doublons.
2. Renseigner les données demandées par le formulaire, puis enregistrer.
3. Ouvrir **Articles / Services** et vérifier le code, la désignation, le type, l’unité, le prix, le groupe de taxe et les informations de stock, selon les champs proposés.
4. Vérifier que les groupes de taxe applicables et le point de vente sont en place.

Les libellés et champs obligatoires sont ceux présentés par l’application. En cas de doute fiscal sur un taux, un groupe ou un type de facture, demander validation au responsable comptable.

## 5. Créer une facture

1. Ouvrir **Facturation** puis sélectionner **Nouvelle facture**.
2. Choisir le type approprié : facture de vente (FV), d’acompte/avance (FT), d’avoir (FA), de vente à l’exportation (EV), d’acompte à l’exportation (ET) ou d’avoir à l’exportation (EA).
3. Choisir le mode de prix proposé (HT ou TTC), renseigner la date si nécessaire et sélectionner le client.
4. Ajouter les lignes d’articles/services et vérifier les quantités, prix et groupes de taxe.
5. Saisir les paiements et, si nécessaire, les commentaires prévus par le formulaire.
6. Relire le client, le type, les lignes, les montants et les paiements avant d’enregistrer.

La facture est créée dans l’application avant sa certification. La validation à l’écran ne remplace pas la vérification des données par l’utilisateur.

### Modifier une facture — restriction critique à respecter

La création place la facture dans l’état `PENDING_SIGNATURE` (en attente de signature/certification), et non dans un état « brouillon » distinct de l’énumération de statuts côté serveur. L’action de modification n’est normalement affichée dans la liste que pour les factures non certifiées. Toutefois, le formulaire d’édition examiné expose aussi un menu **Statut**, et le service API copie le statut envoyé dans la demande de mise à jour. Le service ne présente pas de garde explicite bloquant la modification d’une facture déjà certifiée.

**Consigne opérateur :** ne modifiez jamais le statut d’une facture et ne tentez aucune mise à jour d’une facture certifiée, par l’interface ou par l’API. Si la facture est incorrecte, arrêtez le traitement et faites appliquer la procédure comptable autorisée.

**Consigne administrateur :** cette situation est un écart de contrôle serveur bloquant. Restreindre la fonction de modification aux statuts métier autorisés et retirer le contrôle de statut du formulaire opérateur, puis prouver le refus côté serveur avec [INV-08](./cas-de-test-sfe.md). Le masquage d’un bouton ne constitue pas un contrôle d’accès ou d’intégrité suffisant.

### Certifier et obtenir le PDF

1. Depuis la ligne d’une facture en attente de signature (`PENDING_SIGNATURE`), sélectionner l’action de certification MCF.
2. Attendre la réponse. En cas d’erreur ou d’indisponibilité, ne pas répéter l’opération sans vérifier d’abord l’état de la facture et du MCF.
3. Vérifier le statut et les éléments de sécurité retournés par le MCF.
4. Télécharger le PDF lorsque l’action est disponible (facture certifiée ou duplicata).
5. Contrôler le document produit et le conserver selon les règles de l’entreprise.

Ne pas présenter une facture simplement enregistrée ou un PDF d’essai comme une facture fiscalement certifiée.

## 6. Stocks

Le module **Mouvements de stock** sert à saisir et consulter les entrées, sorties ou ajustements prévus par l’application. Avant chaque enregistrement, vérifier l’article, le type de mouvement, la quantité, le motif/référence et la date affichée. Après une opération, contrôler le mouvement dans l’historique.

La documentation du projet signale que certaines exigences d’inventaire et de contrôle de stock restent à vérifier. Le registre de l’application ne doit donc pas être considéré comme un inventaire physique validé sans rapprochement avec le stock réel.

## 7. Rapports X, A et Z

Depuis **Rapports** :

- **X** : génération quotidienne ou pour une période choisie. Pour une période, renseigner les dates de début et de fin, vérifier leur ordre, puis générer.
- **A** : génération du rapport détaillé des articles. Le service actuel limite la génération à un rapport A par jour et par contribuable.
- **Z** : génération du rapport de clôture journalière. Le service actuel limite la génération à un rapport Z par jour et par contribuable. Traiter cette action comme une clôture opérationnelle : rapprocher les ventes et paiements et suivre la procédure interne avant de la lancer.

À la fin, vérifier le rapport affiché, noter son identifiant/sa séquence et télécharger son PDF. Une erreur indiquant qu’un A ou un Z a déjà été généré signifie qu’il faut retrouver le rapport existant ou contacter l’administrateur ; ne pas contourner cette restriction.

## 8. État MCF et journal électronique

### Contrôler le MCF

Le tableau de bord présente un état MCF actualisé périodiquement. La page **Certification MCF** permet de rafraîchir l’état et de charger les rapports MCF proposés. Un statut « Connecté » n’atteste pas, à lui seul, la conformité d’une facture ou du système.

Si le MCF est déconnecté, bloqué ou en erreur : arrêter les certifications, relever l’heure et le message, puis suivre la procédure d’incident et contacter l’administrateur.

### Contrôler le journal

1. Ouvrir **Journal électronique**.
2. Rechercher l’événement pertinent par les filtres proposés.
3. Ouvrir son détail si nécessaire.
4. Utiliser **Vérifier la chaîne** et conserver le résultat.

Une chaîne invalide, un événement manquant ou une divergence doit être immédiatement signalé. Ne pas modifier manuellement le journal, sauf procédure exceptionnelle réservée à l’administrateur.

## 9. Dépannage rapide

| Situation | Vérifications / action |
|---|---|
| Connexion refusée | Vérifier l’identifiant et le mot de passe ; demander à l’administrateur de vérifier l’état du compte |
| Module ou action absent | Vérifier le profil et les permissions auprès de l’administrateur |
| Licence refusée ou expirée | Transmettre le message à l’administrateur ; ne pas recréer de licence sans autorisation |
| Client/article introuvable | Vérifier les filtres et les données de référence ; demander la création au responsable autorisé |
| Facture non modifiable / PDF absent | Vérifier le statut : l’édition est limitée avant certification et le PDF est conditionné par le statut prévu |
| MCF indisponible | Arrêter les certifications, relever le message et prévenir le support |
| Rapport A/Z déjà généré | Consulter les documents déjà produits et transmettre l’identifiant de l’erreur au responsable |
| Chaîne du journal invalide | Suspendre toute intervention manuelle et escalader avec la date et le résultat affiché |

## 10. Documents associés

- [Manuel de contrôle](./manuel-controle-sfe.md)
- [Brochure du SFE](./brochure-sfe.md)
- [Tableau de conformité des spécifications techniques](./tableau-conformite-specifications-techniques.md)
- [Cas de test](./cas-de-test-sfe.md)
- [État des lieux de conformité existant](../rapports_conformité.md)

## 11. Référence détaillée du formulaire de facture

Le formulaire regroupe les informations ci-dessous. Les listes peuvent évoluer avec la version déployée.

### Informations générales

| Champ | Valeur / action | Contrôle utilisateur |
|---|---|---|
| Année | Année de facture (obligatoire dans le formulaire) | Vérifier l’année d’émission et le paramétrage de la séquence |
| Type | FV, FT, FA, EV, ET ou EA | Sélectionner selon la nature réelle de l’opération |
| Mode de prix | HT ou TTC | Doit correspondre au prix saisi et à la règle validée |
| Date d’émission | Date et heure si le formulaire la demande | Ne pas antidater ni modifier l’heure pour masquer un incident |
| Client | Sélection par nom, e-mail ou téléphone | Vérifier identité, type et données fiscales |
| Groupe TVA | Groupe applicable, si proposé | Faire confirmer le groupe/taux par le responsable comptable |
| Groupe PSVB | Champ obligatoire du formulaire observé | Vérifier qu’il s’agit bien du groupe applicable ; ne pas supposer que « aucun » est sélectionnable |

### Lignes

Ajouter une ligne, rechercher et sélectionner l’article/service existant, puis vérifier le code, la désignation, la quantité, le prix unitaire et la remise affichée. Le formulaire indique que le prix, la TVA et le stock sont préremplis à la sélection ; contrôler ces valeurs avant de valider. La quantité doit être strictement positive côté modèle.

Le formulaire utilise le libellé « Remise % », mais les données métier portent le nom `discountAmount` et l’algorithme de calcul du code doit être vérifié avant interprétation fiscale. En cas de doute, ne pas modifier ce champ sans validation du responsable.

### Récapitulatif et paiement

Contrôler séparément le total HT, la TVA, la taxe spécifique et le total TTC. Le formulaire permet également de saisir le total en lettres et le timbre quittance. Le timbre quittance est indiqué comme restant à implémenter dans le calcul automatisé ; vérifier son traitement selon la procédure comptable approuvée.

Un paiement comporte :

| Donnée | Détail |
|---|---|
| Mode | Espèces, chèque, virement, carte bancaire, Mobile Money ou crédit |
| Montant | Strictement positif à l’enregistrement |
| Référence | Facultative selon l’interface ; renseigner le numéro de chèque ou l’identifiant de transaction quand disponible |
| Banque / organisme | Facultatif selon l’interface ; renseigner lorsqu’il s’applique |

Le formulaire affiche le total payé et la différence (reste à payer ou excédent). Cet affichage ne doit pas être interprété comme une preuve que le serveur interdit un paiement incohérent : effectuer un rapprochement séparé.

### Commentaires

Le formulaire accepte au plus huit lignes. Les codes affichés vont de A à H ; le formulaire observé n’autorise la saisie active que pour certains codes et réserve d’autres choix. Les libellés visibles comprennent notamment une référence d’exonération et une base juridique. Employer les codes et contenus uniquement selon les pièces justificatives et la spécification applicable.

## 12. États de facture à comprendre

L’énumération métier côté serveur comprend :

| Code | Sens |
|---|---|
| `PENDING_SIGNATURE` | Facture en attente de signature/certification ; état initial observé lors de la création |
| `CERTIFIED` | Certification MCF réussie selon l’état stocké |
| `SYNCHRONIZED` | Facture synchronisée/transmise au serveur central selon la description du modèle |
| `CANCELLED` | Annulation décrite par le modèle comme réalisée via une facture d’avoir |

L’interface propose aussi des libellés de statut qui ne correspondent pas exactement à cette énumération, dont `DRAFT`. Ne déduisez donc pas l’état réglementaire d’un libellé d’écran seul : vérifiez le statut retourné par l’application et faites corriger toute divergence. La certification serveur n’accepte qu’une facture à l’état `PENDING_SIGNATURE`.

## 13. Gestion des référentiels et des accès

### Données de référence

- **Clients :** nom, type, statut actif, e-mail, téléphone, adresse, IFU, RCCM, raison sociale et contribuable lors de l’édition. Les catégories observées sont CC (client comptant), PM (personne morale), PP (personne physique) et PC (personne physique commerçant) ; le modèle indique que l’IFU est requis pour PM et PC. Confirmer toute règle obligatoire dans les textes et formulaires actuels.
- **Articles :** contribuable, code, type, désignation, unité, prix unitaire HT, quantité de stock, état actif et groupe TVA par défaut.
- **Groupes de taxe :** ne pas créer/modifier un taux sans approbation comptable et preuve réglementaire.
- **Points de vente :** confirmer l’adresse et les attributs associés auprès de l’administrateur.

### Rôles et permissions

Les cartes du tableau de bord filtrent les modules par permission ; les boutons sensibles affichent également des permissions ciblées. L’API applique en outre des contrôles d’autorité sur plusieurs opérations. Demander le profil minimal nécessaire. Si un bouton manque, si un menu est visible sans action autorisée ou si un accès est refusé, fournir au support le nom du module, l’action et l’identifiant du compte — jamais le mot de passe ni le jeton.

## 14. Référence rapide des opérations API (support/administration)

Cette annexe sert au diagnostic par les personnes habilitées ; elle n’est pas un mode d’emploi pour contourner l’interface. Toutes les opérations ci-dessous doivent respecter l’authentification, les permissions, les limites de l’organisation et les contrôles de la version déployée.

| Fonction | Opération connue |
|---|---|
| Connexion / déconnexion / renouvellement | `POST /v1/auth/login`, `POST /v1/auth/logout`, `POST /v1/auth/refresh` |
| Clients / articles | `/v1/customers`, `/v1/items` |
| Factures | `/v1/invoices` ; certification `POST /v1/invoices/{id}/certify` ; PDF `GET /v1/invoices/{id}/pdf` |
| Facture par API | Création `POST /v1/invoices`, lecture `GET /v1/invoices[/{id}]`, modification `PUT /v1/invoices` |
| Rapports SFE | `POST /v1/reports/x`, `/z`, `/a` ; détail `GET /v1/reports/{id}` ; PDF `GET /v1/reports/{id}/pdf` |
| Configuration MCF du compte | `GET /v1/mcf-configs/me`, `POST /v1/mcf-configs/me` ; l’écran observé propose également `GET /v1/mcf-configs/me-or-first` |
| État/commandes MCF | Base `/v1/sfe/mcf` ; statut `GET /status` ; vérification `POST /check` |
| Journal électronique | Base `/v1/sfe/journal` ; consultation paginée, détail `/{id}`, vérification `GET /verify-chain` |
| Mouvements de stock | `/v1/stock-movements` |
| Point de vente de l’utilisateur | `/v1/points-of-sale/me` et `/mine` selon le contrôleur |
| Utilisateur connecté | `GET /v1/users/me` |

Ne jamais inclure un mot de passe, JWT, clé de licence ou donnée client réelle dans une capture, un ticket non confidentiel ou une documentation de test.

## 15. Vérifications avant clôture de l’opération

Avant de remettre ou d’archiver un document :

1. vérifier le contribuable, le point de vente, le client et le type d’opération ;
2. comparer chaque ligne et chaque paiement aux pièces justificatives ;
3. confirmer le statut et la réponse MCF, s’il s’agit d’une facture qui doit être certifiée ;
4. inspecter le PDF et le QR code avec les critères validés en vigueur ;
5. relier le document aux rapports et à l’écriture du journal concernés ;
6. conserver les pièces selon la politique de l’entreprise et les obligations applicables.

Les validations de cette liste doivent être formalisées et signées par le responsable habilité ; ce manuel ne définit pas une durée légale de conservation.

## 16. Procédures des autres modules

### Configurer le MCF

La page **Ma configuration MCF** s’affiche en lecture seule après chargement. Utiliser **Créer ma configuration** ou **Modifier**, selon que la configuration existe.

1. Choisir le mode communiqué par l’administrateur MCF : série (`serial`) ou réseau (`network`).
2. En mode **série**, saisir le port, le baud rate, le nombre de bits de données, les bits d’arrêt et la parité reçus pour le matériel effectivement installé.
3. En mode **réseau**, saisir l’hôte, le port et, si nécessaire, le délai d’attente recommandé par l’intégrateur.
4. Ne pas deviner ces paramètres ; conserver la fiche d’installation du MCF et faire valider toute modification.
5. Enregistrer, recharger la configuration, puis demander un test de communication autorisé.
6. Vérifier que la configuration est rattachée au contribuable courant, puis contrôler la page **Certification MCF**.

Les valeurs réseau doivent être saisies uniquement dans l’environnement et le réseau autorisés. Ne pas exposer une adresse, un port ou un relevé de configuration dans un document public.

### Gérer les utilisateurs, profils et permissions

1. Dans **Profils**, créer un profil avec un nom et une description permettant d’identifier sa fonction.
2. Sélectionner uniquement les permissions liées aux tâches du profil. Les commandes **Tout sélectionner** / **Tout désélectionner** n’offrent pas un modèle de moindre privilège ; éviter la sélection complète pour un profil courant.
3. Dans **Utilisateurs**, renseigner le nom, le prénom, le nom d’utilisateur, et les coordonnées utiles ; associer le profil approprié et activer le compte seulement après validation.
4. À la création d’un utilisateur, saisir un mot de passe initial selon les règles de l’organisation et le transmettre de façon sécurisée. En édition, laisser le champ du nouveau mot de passe vide pour le conserver.
5. Ouvrir une session de vérification avec le compte nouvellement créé ; tester les pages et les opérations permises et refusées.
6. Désactiver un utilisateur sortant ou compromis, puis faire révoquer les sessions selon la procédure informatique.

Ne jamais communiquer ni stocker de mot de passe ou de JWT dans un ticket ou une preuve partagée.

### Gérer le point de vente et le contribuable

Le formulaire de point de vente demande un nom ; les autres champs proposés comprennent un code, l’adresse physique, le téléphone, la section, le bloc et la parcelle, ainsi qu’un état actif/inactif. Les données cadastrales doivent être saisies selon les pièces officielles et vérifiées sur les factures. Le choix du contribuable lors de l’édition doit être revu pour éviter un rattachement involontaire.

Pour le contribuable, reporter fidèlement les données des documents officiels. Les corrections d’IFU, de régime, de nom légal ou de rattachement doivent faire l’objet d’une approbation et d’un contrôle sur un document de test avant production.

### Administrer licences et groupes de taxes

- Dans **Licences**, une personne habilitée peut créer ou consulter les licences et voir les données présentées. L’activation par clé est une opération distincte. Vérifier contribuable, clé et dates auprès du fournisseur autorisé ; ne pas confondre une licence produit avec une homologation SFE.
- Dans **Groupes TVA** et **Prélèvement à la source**, vérifier les valeurs et leur source officielle avant création ou modification. Ne pas inventer un taux ou affecter un client à un groupe uniquement pour débloquer une sauvegarde.
- Toute modification de paramètres fiscaux doit être approuvée, documentée, testée sur environnement de recette, puis vérifiée sur facture et rapports.

### Enregistrer un mouvement de stock

1. Ouvrir **Mouvements de stock** puis **Nouveau mouvement**.
2. Sélectionner l’article et le type : `IN` (entrée), `OUT` (sortie), `RETURN` (retour) ou `ADJUST` (ajustement).
3. Saisir la quantité, la référence et une note explicative. Le formulaire propose aussi l’option **Quantité absolue** ; comprendre l’impact sur le solde avant de l’utiliser.
4. Vérifier la quantité résultante et le mouvement après sauvegarde.
5. Modifier/désactiver un mouvement uniquement après autorisation, avec justificatif et rapprochement.

La mise à jour d’une quantité de stock n’est pas une preuve d’inventaire physique. Conserver le comptage et les pièces hors de l’application suivant la procédure de l’entreprise.

## 17. Points de sécurité pour le navigateur

- Utiliser uniquement l’URL HTTPS officielle communiquée pour l’environnement de travail.
- Ne pas laisser une session ouverte sur un poste partagé ; se déconnecter et verrouiller le poste.
- Ne pas partager l’écran avec le jeton d’authentification, les clés ou des données client non nécessaires.
- Ne jamais envoyer de vrai document fiscal vers l’environnement d’essai.
- En cas de suspicion de compte compromis, cesser les opérations, signaler immédiatement l’incident et demander la révocation des sessions.
