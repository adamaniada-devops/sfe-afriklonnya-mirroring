# SFE Afrik Lonnya

## La facturation et le suivi de l’activité, réunis dans un même outil

**SFE Afrik Lonnya** est une application de gestion et de facturation électronique conçue pour aider les entreprises à organiser leurs données commerciales, préparer leurs factures et suivre les opérations liées à leur activité.

### Une gestion structurée

- **Facturation** : création et suivi de factures de vente, d’acompte, d’avoir et d’exportation.
- **Clients et articles** : référentiels centralisés de clients, produits et services.
- **Fiscalité paramétrable** : groupes de TVA et de prélèvement à la source.
- **Points de vente et utilisateurs** : organisation des accès, profils et permissions selon la configuration.
- **Suivi des stocks** : enregistrement et consultation des mouvements pris en charge.

### Des outils de suivi

- **Certification MCF** : consultation de l’état du Module de Certification Fiscale et accès aux opérations de certification prévues par l’application.
- **Rapports X, A et Z** : génération de rapports de suivi, de détail des articles et de clôture.
- **Journal électronique** : consultation des événements et contrôle de la chaîne d’intégrité proposée.
- **Documents PDF** : téléchargement des factures admissibles et des rapports générés.
- **Licences** : suivi de l’accès au service en fonction de la licence de l’organisation.

### Pour qui ?

L’application s’adresse aux équipes qui préparent et suivent les factures, aux responsables de caisse et de comptabilité, aux gestionnaires de stock et aux administrateurs du système.

### Une organisation par permissions

Les modules et actions affichés varient selon le profil de l’utilisateur. Les responsables peuvent gérer les utilisateurs, profils et permissions, tandis que les opérateurs disposent des fonctions nécessaires à leurs tâches.

### Pour démarrer

1. Faire configurer l’organisation, ses utilisateurs, points de vente, paramètres de taxe et articles.
2. Vérifier la licence et la configuration MCF.
3. Créer une facture, contrôler ses données, puis la soumettre au MCF selon la procédure en vigueur.
4. Suivre les rapports et rapprocher les résultats avec les justificatifs de l’entreprise.

## Information importante

La présence de fonctions de facturation, de certification, de rapports ou de journal ne constitue pas, à elle seule, une preuve d’homologation ni une garantie de conformité réglementaire. L’[état des lieux de conformité du projet](../rapports_conformité.md) relève plusieurs points à corriger ou à valider avant toute affirmation de conformité officielle. La mise en service doit être précédée des vérifications techniques, réglementaires et opérationnelles applicables auprès des autorités compétentes.

**SFE Afrik Lonnya — un espace de travail pour structurer les opérations de facturation de l’entreprise.**

---

## Vue d’ensemble du parcours

**Configurer → Préparer → Facturer → Contrôler → Suivre**

1. **Configurer** l’entreprise, le contribuable, le point de vente, les utilisateurs, les droits et les paramètres de communication MCF.
2. **Préparer** les fiches clients et le catalogue d’articles/services.
3. **Facturer** avec le type, les lignes, le mode HT/TTC, les paiements et les renseignements complémentaires requis.
4. **Certifier** les factures admissibles au moyen du MCF configuré, puis récupérer le PDF correspondant en cas de succès.
5. **Suivre** l’activité dans les rapports et le journal électronique, en rapprochant les résultats aux pièces comptables et de stock.

## Fonctionnalités détaillées

### Factures et règlements

Types d’opérations proposés dans le formulaire :

- FV — vente ;
- FT — acompte/avance ;
- FA — avoir ;
- EV — vente à l’exportation ;
- ET — acompte à l’exportation ;
- EA — avoir à l’exportation.

Les lignes comportent la référence d’article/service, la quantité, le prix, une remise, le groupe de taxation et les montants calculés. Les règlements peuvent être associés à un mode, un montant, une référence et un établissement bancaire/organisme. Les modes exposés par le produit comprennent espèces, chèque, virement, carte bancaire, Mobile Money et crédit.

### Administration et gestion

Les menus comprennent également la gestion des utilisateurs, profils et permissions, contribuables, points de vente, groupes de TVA et de prélèvement, licences et mouvements de stock. Leur disponibilité dépend des privilèges du compte et de la configuration installée.

## Informations de déploiement

Le produit comporte une interface web Vue.js et un service API Java/Spring Boot, avec un stockage de données configuré pour le déploiement. Les exigences réelles d’hébergement, navigateur, réseau, sauvegarde, performance, disponibilité, chiffrement et restauration doivent être confirmées dans la documentation d’exploitation de la version installée ; la présente brochure ne constitue pas une fiche d’engagement de service.

Avant toute mise en service, le responsable technique doit renseigner et valider :

| Élément à compléter | Valeur de la version déployée |
|---|---|
| URL et environnement (test/production) | À renseigner |
| Version du frontend et de l’API | À renseigner |
| SGBD/version et stratégie de sauvegarde | À renseigner |
| Modèle/version du MCF pris en charge | À renseigner |
| Navigateurs testés | À renseigner |
| Support, horaires et canal d’escalade | À renseigner |
| Responsable de l’entreprise / intégrateur | À renseigner |

## Limites et transparence

Le logiciel propose la génération de documents, des interactions avec un MCF, des rapports et un journal chaîné. Ces fonctions ne garantissent pas en soi :

- l’homologation officielle du SFE, du MCF ou de l’intégration ;
- l’exactitude fiscale des paramètres ou de chaque calcul ;
- la conformité de toutes les mentions générées sur chaque type de document ;
- la disponibilité d’un MCF ou d’un réseau externe ;
- l’exhaustivité d’un inventaire physique ou d’un rapprochement comptable ;
- un niveau précis de disponibilité, de support ou de sécurité sans contrat et preuve associés.

Le diagnostic technique du dépôt indique que plusieurs exigences nécessitent correction ou validation, notamment l’ISF, le calcul PSVB, les détails de taxe et d’autres mentions PDF, les structures de rapports, le protocole MCF et certains contrôles. Avant diffusion auprès des clients, faire valider les allégations commerciales par le responsable produit et conformité.

## Informations de contact à compléter avant diffusion

- Éditeur / entité responsable : **à renseigner**
- Adresse et coordonnées : **à renseigner**
- Site web : **à renseigner**
- Assistance / support : **à renseigner**
- Version de la brochure : **1.1 — projet de contenu, à valider**

Ne pas publier la brochure avec des champs « à renseigner » ni remplacer ces champs par des coordonnées ou certifications non vérifiées.
