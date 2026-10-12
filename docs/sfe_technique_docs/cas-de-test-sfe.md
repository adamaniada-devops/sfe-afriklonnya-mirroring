# Cas de test — SFE Afrik Lonnya

**Version du document :** 1.0  
**Date de validation éditoriale :** À renseigner  
**Statut général :** cas proposés, à exécuter sur un environnement de test avec données fictives.

> Les résultats ne sont pas présumés. « Attendu » décrit le critère de réussite ; toute exécution doit ajouter le résultat réel, la preuve et la version testée. Ne pas utiliser de données fiscales réelles ni déclencher une certification de production pour des essais.

## 1. Préparation des essais

- Utiliser un environnement isolé de la production et une base restaurable.
- Utiliser des comptes nominatifs de test avec des profils autorisé et non autorisé.
- Préparer un contribuable de test, un point de vente, des groupes de taxes, un client, un article stocké et un service non stocké.
- Préparer un MCF de test ou une simulation autorisée pour les tests de certification. Si aucun environnement MCF d’essai n’existe, marquer les cas dépendants **bloqués**, sans envoyer de fausses factures au MCF de production.
- Consigner pour chaque exécution : ID du cas, version du SFE, date/heure, données d’entrée, résultat réel, statut, preuve (capture/log/PDF), anomalie liée et exécutant.

**Légende :** P0 = bloquant avant mise en service ; P1 = important ; P2 = complémentaire.

## 2. Parcours fonctionnels

| ID | Priorité | Préconditions | Étapes synthétiques | Résultat attendu | Statut initial |
|---|---:|---|---|---|---|
| AUTH-01 | P0 | Compte actif existant | Se connecter avec identifiant valide et mot de passe correct | Session ouverte, identité et permissions du profil chargées | À exécuter |
| AUTH-02 | P0 | Compte actif existant | Se connecter avec mot de passe erroné | Accès refusé, message d’échec ; aucune session valide créée | À exécuter |
| AUTH-03 | P0 | Deux profils avec permissions différentes | Ouvrir un module/action sans permission avec le profil restreint, puis avec le profil autorisé | Action interdite au premier et disponible au second ; l’API refuse aussi l’accès non autorisé | À exécuter |
| AUTH-04 | P0 | Compte/contribuable sans licence valide | Tenter d’accéder à une opération protégée par licence | Accès refusé selon la règle définie, message explicite et absence d’opération métier | À exécuter |
| REF-01 | P1 | Profil gestion autorisé | Créer un client avec les données minimales valides, le rechercher puis le relire | Création réussie ; données conservées et résultat retrouvable | À exécuter |
| REF-02 | P1 | Référentiels configurés | Créer un article stocké et un service non stocké avec taxes pertinentes | Types, unités, prix et rattachements sont conservés conformément au formulaire | À exécuter |
| INV-01 | P0 | Client, article, taxe et utilisateur valides | Créer une facture FV avec une ligne et un paiement cohérent | Facture créée avec identifiant/numéro, lignes, montant et rattachements attendus ; état serveur initial `PENDING_SIGNATURE` | À exécuter |
| INV-02 | P0 | Même environnement | Essayer de créer une facture sans client ou sans données obligatoires | Validation explicite ; aucune facture partielle enregistrée | À exécuter |
| INV-03 | P0 | Jeu de référence approuvé pour HT | Créer une facture taxable en mode HT ; recalculer indépendamment base, taxe et total | Montants/arrondis correspondent au résultat approuvé ; divergences consignées | À exécuter |
| INV-04 | P0 | Jeu de référence approuvé pour TTC | Créer une facture taxable en mode TTC, avec taxe spécifique si applicable | Base, taxes et total correspondent à l’exemple réglementaire approuvé | À exécuter |
| INV-05 | P0 | Groupe PSVB paramétré | Créer une facture assujettie au prélèvement | Base et montant PSVB sont calculés, persistés et affichés conformément à la règle validée | À exécuter |
| INV-06 | P0 | Facture avec plusieurs moyens de paiement | Saisir paiements partiels dont la somme égale le total, puis refaire avec somme insuffisante/excédentaire | Cas exact accepté ; écarts détectés/traités selon les règles métier approuvées | À exécuter |
| INV-07 | P0 | Facture non certifiée modifiable | Modifier une ligne et enregistrer | Mise à jour cohérente des totaux et du stock ; conflits de version détectés | À exécuter |
| INV-08 | P0 | Facture certifiée disponible | Tenter l’édition depuis la liste, ouvrir le formulaire si accessible, puis envoyer une mise à jour directe à l’API | Aucun parcours UI ne permet de modifier une facture certifiée ; l’API refuse toute mise à jour interdite. **Écart bloquant connu :** le formulaire expose le statut et le service recopie `updateDTO.status` sans garde explicite contre `CERTIFIED`. | À exécuter — écart connu |
| INV-09 | P0 | MCF de test joignable | Certifier une facture FV de test | Réponse de certification interprétée correctement ; statut et éléments MCF persistés et journalisés | À exécuter |
| INV-10 | P0 | Facture certifiée | Demander le PDF et contrôler chaque mention du référentiel officiel | PDF produit ; champs, QR, calculs et marquages correspondent à la grille officielle | À exécuter |
| INV-11 | P1 | Facture certifiée | Marquer/produire un duplicata puis télécharger le PDF | Mention duplicata et lien avec l’original corrects ; original inchangé | À exécuter |
| INV-12 | P0 | Facture existante ; droits adéquats | Créer/traiter un avoir FA/EA et vérifier sa relation avec l’original et le stock | Type, référence, montants, statut et impacts sont cohérents avec la procédure validée | À exécuter |
| STOCK-01 | P1 | Article avec stock initial connu | Émettre une vente de quantité disponible et consulter le stock/mouvement | Quantité diminuée d’autant ; mouvement traçable | À exécuter |
| STOCK-02 | P1 | Article avec stock inférieur à la demande | Émettre une vente supérieure au stock disponible | Résultat conforme à la règle de gestion signée ; si la règle interdit le stock négatif, l’opération échoue sans facture ni mouvement partiel | À exécuter |
| STOCK-03 | P1 | Article physique et facture d’avoir | Enregistrer l’avoir et vérifier le stock/mouvement | Effet inverse attendu appliqué une seule fois et correctement tracé | À exécuter |
| REPORT-01 | P0 | Factures de test sur plusieurs jours | Générer un X quotidien puis un X périodique avec bornes définies | Période, factures incluses/exclues, totaux et PDF correspondent aux données filtrées | À exécuter |
| REPORT-02 | P0 | Aucune clôture Z ce jour | Générer Z puis tenter un second Z le même jour | Premier Z séquencé et archivé ; seconde tentative explicitement refusée | À exécuter |
| REPORT-03 | P0 | Aucune génération A ce jour | Générer A puis tenter un second A le même jour | Premier A séquencé ; seconde tentative explicitement refusée | À exécuter |
| REPORT-04 | P0 | Rapports générés par un autre contribuable de test | Lire/télécharger le rapport avec un utilisateur non rattaché à ce contribuable | Accès refusé ; aucune donnée étrangère révélée | À exécuter |
| REPORT-05 | P1 | Rapport X, A ou Z généré | Ouvrir le détail par ID et télécharger le PDF | Contenu et séquence identiques entre détail, données enregistrées et PDF | À exécuter |
| MCF-01 | P0 | MCF de test accessible | Rafraîchir la page Certification MCF et charger un rapport MCF | État, heure et résultat de rapport affichés ; erreurs visibles en cas d’échec | À exécuter |
| MCF-02 | P0 | Simulateur/déconnexion de test | Rendre le MCF indisponible puis lancer une certification | Erreur explicite ; facture non marquée certifiée sans réponse valide | À exécuter |
| JOUR-01 | P0 | Événements métier de test existants | Vérifier la chaîne du journal puis consulter les événements liés aux factures/rapports | Intégrité signalée ; événements nécessaires retrouvables et ordonnés | À exécuter |
| JOUR-02 | P0 | Environnement de test isolé | Altérer une entrée/empreinte selon le protocole de test autorisé puis vérifier la chaîne | Altération détectée ; incident traçable | À exécuter |
| LIC-01 | P1 | Licence de test expirée ou révoquée | Tenter l’accès métier puis avec une licence valide | Refus/autorisation selon l’état ; aucune confusion avec l’homologation du SFE | À exécuter |

## 3. Cas détaillés et jeux de données

Les identifiants de taxe et taux ci-dessous doivent être fournis par le jeu d’essai approuvé ; ne pas inventer de taux réglementaire pour remplir une précondition. Tous les montants de cet exemple sont des montants de calcul contrôlé, pas une déclaration sur les taux fiscaux applicables.

### Calcul de référence indépendant

Pour isoler la formule HT arithmétique, préparer une facture de test fictive avec **un groupe de taxe de test à 10 %**, deux unités à 10 000 FCFA, une remise de 10 % et aucune taxe spécifique, si le MCF de test accepte le jeu.

| Étape de calcul | Résultat arithmétique attendu du jeu synthétique |
|---|---:|
| Quantité × prix unitaire HT | 2 × 10 000 = 20 000 FCFA |
| Remise de 10 % | 2 000 FCFA |
| Base HT après remise | 18 000 FCFA |
| TVA synthétique de 10 % | 1 800 FCFA |
| Total TTC arithmétique | 19 800 FCFA |

Comparer le calcul applicatif avec ce vecteur de base puis avec des jeux officiels validés, incluant les arrondis aux frontières et l’agrégation multi-lignes par groupe. Le résultat de ce jeu synthétique n’établit pas à lui seul la règle réglementaire.

### Résultats à reporter pour les cas principaux

#### AUTH-03 — permissions négatives et positives

1. Préparer un profil ne possédant pas `SFE_INVOICE_CREATE` et un profil qui le possède.
2. Vérifier le tableau de bord et le bouton **Nouvelle facture** avec chaque compte.
3. Appeler l’API `POST /v1/invoices` avec le compte restreint.
4. Rejouer avec un utilisateur autorisé.

**Réussite :** le premier compte ne peut ni voir l’action autorisée ni exécuter l’API ; l’API retourne un refus d’accès. Le compte autorisé peut créer une facture valide. Noter les codes HTTP réels et l’absence d’enregistrement lors du refus.

#### INV-06 — paiements et cohérence du total

Pour une facture de total de test 19 800 FCFA, essayer : un paiement unique de 19 800 ; deux paiements 10 000 + 9 800 ; un paiement de 19 799 ; un paiement de 19 801 ; absence de paiement ; paiement nul ou négatif.

**Réussite :** comportement défini et appliqué côté serveur pour chacun des six jeux. Vérifier la persistance après rechargement. Le montant individuel nul/négatif doit être rejeté par la validation du modèle ; le contrôle global d’égalité est une anomalie à suivre tant que le comportement serveur n’est pas prouvé.

#### INV-08 — protection des factures certifiées

1. Obtenir une facture test certifiée par le MCF de test.
2. Vérifier que la liste masque l’action d’édition pour la facture certifiée ; tenter d’ouvrir le formulaire et de modifier une ligne, le client, le montant, le point de vente et le statut.
3. Tenter les mêmes modifications directement avec `PUT /v1/invoices` et un utilisateur ayant `SFE_INVOICE_UPDATE`.
4. Relire la facture, son PDF, ses compteurs et le journal après chaque requête.

**Réussite :** l’interface n’offre aucun chemin permettant de modifier une facture certifiée, et le serveur refuse toute mise à jour interdite ; facture, PDF, numéro, preuve MCF et journal restent inchangés. **Risque déjà visible dans le code examiné :** le formulaire d’édition expose le statut, le service recopie celui soumis par le DTO et aucune garde `CERTIFIED` n’a été constatée. Classer en **Échec connu / bloquant P0** tant que le correctif serveur et la preuve du rejeu ne sont pas disponibles.

#### INV-09 / MCF-02 — certification et erreurs ambiguës

1. Vérifier l’état MCF et enregistrer le statut initial de la facture.
2. Certifier avec une réponse réussie et relire les éléments de sécurité enregistrés.
3. Simuler un refus MCF, une coupure avant réponse, une réponse invalide et une coupure après réponse mais avant confirmation à l’interface.
4. Rechercher si une nouvelle tentative pourrait générer une seconde certification ou un numéro divergent.

**Réussite :** aucun statut `CERTIFIED` sans réponse de certification valide ; chaque erreur est explicite ; une reprise idempotente ou une procédure de réconciliation permet de déterminer sans ambiguïté si la certification a eu lieu.

#### REPORT-01 / REPORT-02 / REPORT-03 — périodes, doublons et séquences

1. Créer des factures de test avant, exactement au début, pendant, exactement à la fin et après la période X.
2. Soumettre une période débutant après la fin, dans le futur et dépassant la durée maximale annoncée par le service.
3. Générer un premier Z/A, tenter un second immédiatement, puis le jour suivant.
4. Générer plusieurs X dans les limites autorisées.
5. Recommencer avec deux requêtes Z ou A simultanées ; redémarrer l’API entre deux générations.

**Réussite :** borne temporelle et fuseau explicités ; seules les factures inclusives prévues sont agrégées ; chaque rapport accepté a un numéro unique et persistant ; doublons rejetés même sous concurrence. Vérifier le code actuel utilise UTC pour les périodes et un contrôle d’existence avant création ; tester les courses entre requêtes.

#### REPORT-04 — isolation par contribuable

1. Créer un rapport pour le contribuable A.
2. Essayer lecture par ID et PDF avec un utilisateur du contribuable B, un utilisateur sans contribuable, un administrateur global et un utilisateur A.
3. Vérifier également la recherche/listing et les identifiants manquants/inconnus.

**Réussite :** seuls les comptes explicitement autorisés obtiennent les données ; le détail et le PDF appliquent la même isolation. Les erreurs ne divulguent pas le contenu du rapport.

#### JOUR-01 / JOUR-02 — intégrité et complétude du journal

1. Enregistrer les hashes et identifiants d’une série ordonnée d’événements de test.
2. Vérifier une chaîne intacte.
3. Environnement jetable uniquement : altérer une valeur/hachage, supprimer une entrée, permuter deux entrées ou interrompre l’écriture d’un événement métier.
4. Refaire la vérification et rapprocher les journaux avec factures certifiées et rapports générés.

**Réussite :** toutes les altérations sont détectées ; les opérations critiques ne peuvent pas laisser une facture/rapport accepté sans les événements requis ; l’alerte n’est pas transformée en résultat positif par une erreur d’accès ou de base.

## 4. Catalogue de tests complémentaires

| ID | Priorité | Préconditions | Étapes synthétiques | Critère de réussite | Statut initial |
|---|---:|---|---|---|---|
| CUST-01 | P1 | Client de chaque type CC, PM, PP, PC | Enregistrer chaque type avec/sans IFU, puis relire le PDF d’une vente de test | Validation et mentions par catégorie conformes au tableau officiel | À exécuter |
| ITEM-01 | P0 | Catalogue de test | Soumettre article sans type, sans code, sans désignation, inactif ou d’un autre contribuable | API applique les champs obligatoires et l’isolation tenant attendus | À exécuter |
| TAX-01 | P0 | Table des groupes issue de la spécification | Comparer les groupes/taux initialisés à l’annexe approuvée | Aucun groupe absent, modifié ou dupliqué ; version et source approuvées | À exécuter |
| TAX-02 | P0 | Tous les groupes PSVB applicables | Calculer la base et le PSVB sur factures HT/TTC contrôlées | Base, taux, montant, arrondi et stockage conformes ; défaut non silencieux | À exécuter |
| TAX-03 | P0 | Au moins deux lignes dans un même groupe et lignes réparties sur plusieurs groupes | Comparer la TVA agrégée par groupe à un calcul de référence | Montants et arrondis par groupe conformes à la règle officielle | À exécuter |
| CALC-01 | P0 | Contrôle indépendant | Tester quantité entière, 3 décimales, 4 décimales, zéro, négatif et valeur limite | Les limites admises sont appliquées uniformément interface/API/DB | À exécuter |
| CALC-02 | P0 | Jeux approuvés HT et TTC | Calculer ligne simple, remise 0 %, remise maximale, mode HT puis TTC | Bases, taxes et totaux identiques aux vecteurs validés | À exécuter |
| CALC-03 | P0 | Taux de test donnant une fraction de centime | Tester plusieurs lignes, chacune arrondie seule puis groupée, et les limites au centime | Règle d’arrondi et point d’agrégation exactement conformes à la spécification | À exécuter |
| CALC-04 | P0 | Article avec taxe spécifique positive | Comparer HT et TTC avec/sans taxe spécifique | Taxe spécifique apparaît et intervient dans la base exactement selon la règle approuvée | À exécuter |
| INV-13 | P0 | Aucun type de vente d’essai existant | Créer séparément les types FT, EV et ET avec leurs données requises | Acceptation/refus, mentions et flux MCF conformes à la spécification pour chacun | À exécuter |
| INV-14 | P0 | Jeu de données avec avoir justifié | Créer FA puis EA avec référence et natures COR/RAN/RAM/RRR proposées | Lien original, nature, valeurs et conséquence métier conformes | À exécuter |
| INV-15 | P1 | Article avec prix et taxe par défaut | Changer l’article sélectionné puis vérifier chaque champ auto-rempli | Prix, code, taxe et unité correspondent à l’article effectif ; pas de valeur résiduelle | À exécuter |
| INV-16 | P1 | Valeur de paiement de test | Créer paiement pour chacun des modes, références et banques pertinents | Valeur stockée correctement, validation du montant, rendu PDF pertinent | À exécuter |
| INV-17 | P0 | Article référencé puis modifié après émission | Émettre facture et modifier ultérieurement fiche catalogue | Snapshot facture conserve les valeurs émises ; historique non réécrit | À exécuter |
| INV-18 | P0 | Six types de document pris en charge | Parcourir création → validation → MCF → PDF / rectification applicable pour FV/FT/FA/EV/ET/EA | Flux, données, séquence, marque et mentions corrects pour chaque type | À exécuter |
| INV-19 | P1 | Acompte test associé à vente finale | Créer le document initial et le document ultérieur prévu par le processus | Références et calculs de solde cohérents, sans double comptabilisation | À exécuter |
| INV-20 | P0 | API de facture | Envoyer total nul/négatif, ligne nulle/négative, prix négatif, quantité excessive, client supprimé | Validation serveur explicite ; aucune donnée partielle/stock altéré | À exécuter |
| INV-21 | P1 | Codes commentaire A–H | Soumettre chacun des huit codes, contenu absent/présent et au-delà de huit | Référentiel officiel, limites, libellés et contenus rendus correctement | À exécuter |
| INV-22 | P0 | Avoir RRR, remise, modification de prix | Appliquer chaque opération à une facture et au PDF correspondant | Nature, calcul, commentaire et traçabilité répondent à la règle approuvée | À exécuter |
| SEQ-01 | P0 | Base isolée, possibilité de suppression logique | Créer facture, supprimer logiquement si autorisé puis créer la suivante ; répéter en parallèle | Numéros jamais réutilisés ; aucune collision ni trou inexpliqué | À exécuter |
| STOCK-04 | P1 | Articles avec stock compté | Compter physiquement, saisir IN/OUT/RETURN/ADJUST et vérifier la quantité après chaque opération | Historique signable et solde calculable ; inventaire distinct du rapport A | À exécuter |
| CASH-01 | P1 | À confirmer selon applicabilité | Chercher dépôts/retraits de caisse dans l’interface et API, tracer une opération test | Fonction et contrôles existent si exigés ; sinon dérogation approuvée et documentée | À exécuter |
| MCF-03 | P0 | MCF d’essai et protocole v1.1 | Comparer chaque trame, checksum/erreur et séquence avec vecteurs officiels | Échange exact sur tous cas officiels, protocole et versions consignés | À exécuter |
| MCF-04 | P0 | Payload et documents accessibles | Comparer identité des champs transmis, réponse MCF, DB et PDF certifié | Aucun écart de valeur, encodage, date, taxe, identifiant ou arrondi | À exécuter |
| MCF-05 | P0 | Horloge de test injectable | Simuler dernière communication DGI aux jours 6, 7 et 8 ; répéter après redémarrage | Message quotidien au seuil, destinataire, date et persistance documentés | À exécuter |
| MCF-06 | P0 | Réponse certif MCF avec compteurs de test | Certifier types de facture pertinents et comparer compteur local/MCF | Compteurs cohérents et monotones ; aucune erreur ignorée/non tracée | À exécuter |
| DOC-01 | P0 | Référentiel officiel de mentions disponible | Contrôler côte à côte chaque champ sur PDF de chaque type, cas client/taxe/paiement conditionnels | Checklist signée ; aucune omission/incohérence obligatoire | À exécuter |
| DOC-02 | P0 | ISF, IFU, NIM et version déclarés en environnements isolés | Comparer config système, réponse MCF, facture, rapport et brochure | Valeurs distinctes, provenant de la bonne autorité et non substituées | À exécuter |
| DOC-03 | P0 | Lecteur/validateur QR officiel ou approuvé | Scanner le QR des factures valides et corrompues | QR accepté/rejeté conformément au format et aux données prescrits | À exécuter |
| DOC-04 | P0 | Profil utilisateur sans lecture journal | Interroger UI et endpoint journal puis réessayer avec profil habilité | Refus côté API et absence d’exposition indirecte | À exécuter |
| DOC-05 | P1 | MCF test, aucun événement local > 7 jours | Démarrer l’application, attendre/avancer l’horloge et vérifier chaque journée | Information conforme, non dupliquée abusivement, journalisable | À exécuter |
| REPORT-06 | P0 | Paramètres de séquence et DB test | Générer A/Z, redémarrer, changer de jour puis générer les suivants | Séquences persistantes, monotones, propres au contribuable et sans réinitialisation | À exécuter |
| REPORT-07 | P0 | Factures types/taxes/ajustements connus | Comparer contenu X et Z avec recalcul indépendant par type et par groupe | Toutes rubriques/valeurs officielles présentes et égales aux sources | À exécuter |
| REPORT-08 | P0 | Ventes et retours d’articles connus avant/après dernier A | Générer A successifs et comparer période, catégorie, quantité et montants par item | Incrémentalité exacte et contenu conforme §5 | À exécuter |
| JOUR-03 | P0 | Exécution de mutations autorisées | Comparer création/modification/erreur/certification/rapport au journal et à la transaction DB | Événements requis complets ; rollback métier et journal cohérents ; entrées immuables | À exécuter |
| CFG-01 | P1 | Configuration MCF absente puis présente | Ouvrir configuration personnelle, créer, relire, modifier et recharger | `GET /v1/mcf-configs/me` et `POST /me` servent le bon contribuable ; pas de confusion avec première config d’un autre tenant | À exécuter |
| CFG-02 | P1 | Deux contribuables de test | Utilisateur A crée/relit sa config ; tenter lecture et modification de B | Isolation de tenant effective même sur endpoint `me-or-first` et API d’administration | À exécuter |
| CFG-03 | P1 | Profil admin et utilisateur sans permission | Modifier groupe de taxe, paramètre, utilisateur et permission selon le rôle | Actions API refusées ou autorisées précisément ; toute modification est traçable | À exécuter |
| HOM-01 | P0 | Dossier documentaire officiel | Rassembler versions, attestations, protocole, matrices de tests et spécimens de PDF | Dossier accepté par le processus d’homologation compétent, sans substitution par licence commerciale | À exécuter |
| OPS-01 | P1 | Sauvegarde d’environnement test | Restaurer DB et fichiers/PDF sur environnement isolé | Données et relations restaurées ; preuve de date, intégrité et procédure consignée | À exécuter |
| OPS-02 | P1 | MCF puis API indisponibles | Simuler panne, rétablir réseau et rejouer contrôle/réconciliation | Aucun doublon, écriture perdue ou statut trompeur ; reprise documentée | À exécuter |
| OPS-03 | P1 | Journaux de test | Vérifier qu’aucune donnée d’authentification secrète n’est écrite dans logs/docs | Aucun mot de passe, token ou clé exploitable visible | À exécuter |
| OPS-04 | P1 | Données et rapports de test archivés | Rechercher puis restituer facture, rapport, journal et preuves depuis archive/sauvegarde | Données retrouvables et lisibles selon le contrôle applicable | À exécuter |

## 5. Règles d’exécution et de triage

- **Réussi :** résultat observé égale au critère attendu ; preuve attachée et version confirmée.
- **Échoué :** comportement observé contredit le critère. Ouvrir un ticket, indiquer la gravité, joindre un élément anonymisé et ne pas réinterpréter le critère après l’essai.
- **Bloqué :** précondition, accès MCF ou référence officielle absente. Préciser qui doit fournir la dépendance et ne pas compter le cas comme réussi.
- **Non applicable :** décision écrite du responsable conformité avec justification liée à la version des textes.
- **Régression :** rejouer tous les cas P0 concernés après correction, puis les cas P1 dépendants.

## 6. Feuille d’exécution à dupliquer

| Champ | Résultat de l’exécution |
|---|---|
| Identifiant du cas / anomalie | À renseigner |
| Version commit/tag frontend/backend | À renseigner |
| Environnement / base / navigateur | À renseigner |
| Date, heure et fuseau | À renseigner |
| Nom et rôle de l’exécutant | À renseigner |
| Jeux de données anonymisés | À renseigner |
| Étapes réellement exécutées | À renseigner |
| Résultat attendu / observé | À renseigner |
| Statut final | Réussi / Échoué / Bloqué / Non applicable |
| Preuve liée et emplacement sécurisé | À renseigner |
| Ticket, sévérité, responsable et échéance | À renseigner |
| Validation métier / conformité | À renseigner |

## 7. Vérifications réglementaires et spécifications officielles

Ces tests doivent s’appuyer sur les spécifications officielles, et non uniquement sur les valeurs actuelles de l’application.

| ID | Priorité | Vérification | Critère de réussite | Statut initial |
|---|---:|---|---|---|
| DOC-01 | P0 | Mentions obligatoires sur facture PDF | Chaque mention exigée est renseignée, lisible, cohérente et au bon emplacement | À exécuter |
| DOC-02 | P0 | ISF, IFU, NIM et éléments de sécurité | Chaque identifiant provient de la bonne source et les identifiants ne sont pas confondus | À exécuter |
| DOC-03 | P0 | QR code / code SECeF | Structure et contenu validés par un outil ou protocole officiel ; lecture du code possible | À exécuter |
| DOC-04 | P0 | Rapports X/Z : ventilation et séquences | Totaux, ventilation par type/groupe de taxe et numérotation correspondent à la spécification | À exécuter |
| DOC-05 | P0 | Rapport A : période, article et montants | Contenu correspond aux mouvements/factures depuis la borne officielle attendue | À exécuter |
| DOC-06 | P0 | Calculs et arrondis de référence | Quantités, TVA, taxe spécifique, PSVB, remises et totaux correspondent aux cas officiels | À exécuter |
| DOC-07 | P1 | Continuité de numérotation après suppression logique et concurrence | Aucun doublon ni numéro réutilisé ; la séquence survit aux échecs et reprises | À exécuter |
| DOC-08 | P1 | Alerte d’absence de communication MCF > 7 jours | Alerte déclenchée au seuil requis et visible à l’utilisateur concerné | À exécuter |
| DOC-09 | P0 | Revue exhaustive de la spécification officielle applicable et de ses annexes | Chaque clause est analysée séparément, rattachée à une fonction, un propriétaire, une preuve et une décision (conforme, écart, non applicable justifié) ; revue signée par conformité | À exécuter |

## 8. Suivi d’exécution

Dupliquer ce tableau ou ajouter une ligne par exécution :

| ID | Version / environnement | Exécuté le / par | Résultat réel | Statut (Réussi/Échoué/Bloqué) | Preuve / ticket |
|---|---|---|---|---|---|
| Exemple | À renseigner | À renseigner | À renseigner | Non exécuté | — |

## 9. Tests automatisés recensés dans le dépôt

Le dépôt contient notamment un test unitaire `LicenseAccessServiceTest` portant sur l’accès en l’absence de licence valide et le cas d’un utilisateur global sans contribuable. Cela ne couvre pas les cas fonctionnels et réglementaires ci-dessus. Les résultats des tests automatisés doivent être joints séparément à la version et à l’environnement concernés.

## 10. Documents associés

- [Manuel d’utilisation](./manuel-utilisation-sfe.md)
- [Manuel de contrôle](./manuel-controle-sfe.md)
- [Tableau de conformité des spécifications techniques](./tableau-conformite-specifications-techniques.md)
