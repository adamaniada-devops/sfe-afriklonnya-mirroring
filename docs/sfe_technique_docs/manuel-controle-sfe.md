# Manuel de contrôle — SFE Afrik Lonnya

**Version du document :** 1.0  
**Date de validation éditoriale :** À renseigner  
**Public visé :** responsable de caisse, comptable, administrateur SFE et auditeur interne

> Ce manuel décrit des contrôles opérationnels et techniques à réaliser. Il ne vaut pas procédure DGI officielle. Les contrôles marqués « manuel » ne sont pas attestés comme automatisés par le logiciel.

## 1. Objectifs

- Prévenir les erreurs de saisie et les accès inappropriés.
- Vérifier la disponibilité du MCF avant la certification.
- Rapprocher les factures, paiements, rapports et mouvements de stock.
- Repérer rapidement une anomalie de journalisation ou d’intégrité.
- Conserver des éléments de preuve datés et traçables.

## 2. Rôles de contrôle

| Rôle | Responsabilité de contrôle |
|---|---|
| Caissier / agent de facturation | Vérifier les données de facture avant enregistrement et certification ; signaler les erreurs |
| Responsable de caisse / comptable | Rapprocher les ventes, paiements, rapports X/Z et justificatifs |
| Responsable de stock | Contrôler les mouvements et rapprocher le stock physique |
| Administrateur SFE | Comptes, profils, permissions, licence, configuration de l’organisation et MCF |
| Contrôleur / auditeur | Vérifier les preuves, la cohérence des séquences et les journaux sans modifier les données |

Attribuer les permissions selon le principe du moindre privilège. Éviter qu’une même personne crée les paramètres, effectue les ventes et approuve seule le rapprochement.

## 3. Contrôles d’ouverture de journée

À réaliser avant la première facturation, puis à consigner dans le registre de contrôle de l’organisation.

| N° | Contrôle | Mode / preuve attendue | En cas d’anomalie |
|---|---|---|---|
| O-01 | Vérifier la date/heure affichée et l’identité du point de vente utilisé | Manuel ; fiche d’ouverture datée | Corriger le paramétrage via l’administrateur avant émission |
| O-02 | Vérifier l’accès au compte nominatif et l’absence de partage d’identifiants | Manuel ; utilisateur identifié | Faire réinitialiser les accès compromis |
| O-03 | Vérifier l’état de licence de l’organisation | Application / administrateur ; validité documentée | Suspendre le traitement et escalader |
| O-04 | Vérifier la configuration MCF et son état de connexion | Tableau de bord / page Certification MCF ; heure et état relevés | Ne pas lancer de certification ; ouvrir un incident |
| O-05 | Vérifier les données du contribuable et du point de vente | Manuel ; fiche des paramètres approuvés | Demander correction au responsable habilité |
| O-06 | Vérifier les groupes TVA/prélèvement et articles utilisés | Manuel ; liste des paramètres autorisés | Ne pas choisir un groupe au hasard ; faire valider |
| O-07 | Vérifier que les utilisateurs présents ont toujours les droits adaptés | Administration ; liste de comptes et profils | Retirer les droits inutiles après approbation |

## 4. Contrôles avant certification d’une facture

Réaliser les contrôles ci-dessous pour chaque facture avant d’appuyer sur **Certifier** :

1. **Identification** — vérifier le client, son type et ses identifiants lorsque requis.
2. **Nature** — contrôler que le type FV, FT, FA, EV, ET ou EA correspond à l’opération et que l’avoir, le cas échéant, est associé à la référence attendue par la procédure interne.
3. **Lignes** — rapprocher codes, désignations, type d’article, quantités, prix, unités et remises avec les justificatifs.
4. **Taxation** — vérifier le groupe, la base, les taux et les prélèvements avec le responsable comptable.
5. **Totaux** — refaire un contrôle indépendant du total et comparer celui-ci au montant à encaisser.
6. **Règlements** — comparer chaque mode et montant saisi au moyen de paiement reçu et vérifier que le total réglé est cohérent.
7. **Point de vente** — confirmer le point de vente / utilisateur opérationnel attendu.
8. **Relecture finale** — corriger la facture avant certification ; après certification, ne pas tenter de la modifier. Appliquer la procédure autorisée de rectification ou d’avoir.
9. **Réponse MCF** — après soumission, vérifier le résultat et les éléments de sécurité ; conserver la preuve de certification.

L’état des lieux présent dans [rapports_conformité.md](../rapports_conformité.md) relève des écarts possibles concernant les calculs et les mentions PDF. En attendant leur résolution et leur revalidation, un rapprochement indépendant des montants et du document imprimé est nécessaire.

## 5. Contrôles de clôture

### Rapprochement des ventes et règlements

- Comparer les factures émises avec les justificatifs de vente et les paiements enregistrés.
- Distinguer les factures en attente de signature (`PENDING_SIGNATURE`), certifiées, synchronisées et annulées. Le modèle serveur ne comporte pas de statut `DRAFT`, bien que l’interface propose un libellé « Brouillon » : consigner le code réellement retourné.
- Rechercher les doublons, trous de séquence, factures sans paiement rapproché et écarts entre total facturé et encaissé.
- Vérifier séparément les avoirs, acomptes, exportations et duplicatas.
- Documenter chaque écart, son propriétaire et sa résolution ; ne pas effacer une trace pour faire disparaître une différence.

### Rapport X

- Générer le X périodique ou quotidien selon la procédure de caisse.
- Vérifier ses dates, son contenu, ses totaux et son PDF.
- Comparer le résultat à la liste des factures de la même période.
- Conserver l’identifiant, le PDF et le rapprochement.

### Rapport Z

- Faire le rapprochement préalable et confirmer qu’aucune opération de la journée ne reste à traiter.
- Générer Z une seule fois dans la journée, après validation du responsable.
- Contrôler son numéro de séquence, sa période et ses montants ; archiver le PDF.
- Le système limite la génération à un Z par jour, mais la documentation disponible ne démontre pas un verrouillage technique interdisant toute émission ultérieure. La procédure d’exploitation doit donc contrôler le moment de clôture et traiter tout mouvement postérieur comme une anomalie à investiguer.

### Rapport A et stock

- Générer le rapport A selon la fréquence interne (le service actuel limite la génération à une fois par jour).
- Comparer les articles, quantités et valeurs disponibles dans le rapport aux factures et mouvements de stock.
- Effectuer un inventaire physique séparé ; l’état des lieux indique qu’un rapport d’inventaire indépendant n’est pas établi comme disponible.

## 6. Contrôle du journal électronique

À chaque clôture ou selon la fréquence d’audit :

1. Ouvrir le journal électronique et filtrer les événements de la période.
2. Examiner les événements de facturation, certification et génération des rapports.
3. Vérifier la chaîne cryptographique.
4. Consigner le résultat, la date, l’utilisateur et la période contrôlée.
5. Pour une chaîne invalide ou un événement incohérent : préserver les captures et identifiants concernés, suspendre les modifications manuelles et escalader immédiatement.

La présence d’une vérification cryptographique ne prouve pas que tous les événements requis ont été journalisés ni que le contenu métier est complet. Il faut aussi rapprocher les journaux et opérations sources.

## 7. Contrôles administratifs périodiques

| Fréquence suggérée | Contrôle | Preuve à conserver |
|---|---|---|
| Hebdomadaire | Revue des comptes actifs, profils et permissions | Export/capture daté, approbation du responsable |
| Hebdomadaire | Revue des échecs MCF et événements de journal atypiques | Liste des incidents et tickets |
| Mensuelle | Vérification de l’expiration licence, des paramètres contribuable/points de vente et des contacts responsables | Fiche de revue signée |
| Mensuelle | Rapprochement des séquences facture/rapports et recherche de trous ou répétitions | Rapport de rapprochement |
| Mensuelle | Rapprochement physique du stock et des mouvements enregistrés | Inventaire signé, écarts et décisions |
| Après changement | Re-test ciblé d’un changement de paramètres, logiciel, MCF ou permissions | Version, auteur, validation et cas de test |
| Selon politique informatique | Sauvegarde et test de restauration base/données et pièces PDF | Journaux de sauvegarde et compte rendu de restauration |

La sauvegarde/restauration doit être assurée par l’infrastructure de déploiement ; ce manuel ne suppose pas qu’une fonction de sauvegarde est disponible dans l’interface SFE.

## 8. Gestion des incidents

Pour tout incident, consigner : date/heure, utilisateur, point de vente, facture/rapport concerné, état MCF, message exact, résultat du contrôle et action effectuée.

| Incident | Réponse immédiate |
|---|---|
| MCF hors ligne ou bloqué | Arrêter les certifications ; ne pas déclarer une facture certifiée sans réponse valide |
| Montant ou mention PDF incohérent | Préserver la facture et le PDF, suspendre la remise au client jusqu’à arbitrage comptable |
| Rapport Z déjà généré / tentative de double clôture | Ne pas relancer ; retrouver le rapport et faire vérifier l’activité postérieure |
| Chaîne du journal invalide | Préserver les preuves et escalader à l’administrateur ; aucune correction manuelle non autorisée |
| Permission trop large / compte inconnu | Faire désactiver ou restreindre le compte selon la procédure approuvée ; conserver la trace |
| Licence non valide | Suspendre l’usage concerné et contacter l’administrateur |
| Écart de stock ou paiement | Isoler l’écart, rapprocher les pièces et faire approuver toute régularisation |

## 9. Registre de contrôle minimal

Pour chaque vérification, enregistrer au minimum :

| Champ | Exemple de valeur |
|---|---|
| Date et heure | `AAAA-MM-JJ HH:mm` |
| Organisation / point de vente | Nom ou identifiant |
| Contrôle effectué | Code O-01, clôture Z, chaîne du journal, etc. |
| Période / objet examiné | Date, numéro de facture ou identifiant de rapport |
| Résultat | Conforme / anomalie / non applicable |
| Preuve | Référence du PDF, capture, export ou ticket |
| Contrôleur / approbateur | Nom et rôle |
| Action et échéance | Description, responsable et statut |

## 10. Documents associés

- [Manuel d’utilisation](./manuel-utilisation-sfe.md)
- [Tableau de conformité des spécifications techniques](./tableau-conformite-specifications-techniques.md)
- [Cas de test](./cas-de-test-sfe.md)

## 11. Contrôle renforcé avant mise en service

Les contrôles ci-dessous sont des critères bloquants d’acceptation interne tant que les écarts correspondants ne sont pas levés par preuve.

| ID | Condition de sortie | Responsable | Preuve minimale |
|---|---|---|---|
| GO-01 | Identifiant ISF distinct de l’IFU, configuré à partir de la source autorisée et rendu de façon identique dans les documents concernés | Administrateur / conformité | Attestation et comparaison facture/rapport |
| GO-02 | Calcul HT/TTC, arrondis, groupes de taxation, taxe spécifique, remises et PSVB validés sur des vecteurs approuvés | Comptabilité / QA | Feuille de calcul de référence, résultats d’essai, version |
| GO-03 | La mise à jour API refuse effectivement toute modification interdite d’une facture certifiée, y compris un changement de statut | Développement / QA | Tests d’intégration authentifiés réussis et réponse serveur de refus |
| GO-04 | Mentions obligatoires de facture et rapport, PDF et QR contrôlés sur chaque type de document | Conformité / comptabilité | Matrice signée avec exemplaires PDF anonymisés |
| GO-05 | Protocoles MCF et SECeF comparés au protocole officiel et essais réussis sur MCF d’homologation | Responsable MCF / conformité | Version du protocole et rapport de tests d’interopérabilité |
| GO-06 | Règles de numérotation prouvées en échec, reprise, suppression logique, charge concurrente et redémarrage | Développement / QA | Tests de concurrence et extraction des séquences |
| GO-07 | Aucun rapport X/A/Z ne manque de champ réglementaire obligatoire ; accès et isolation multi-contribuable vérifiés | Comptabilité / QA | Comparaison modèle/API/PDF avec références officielles |
| GO-08 | Chaîne du journal vérifiée après événements réels de test ; événements requis complets et écriture cohérente avec la transaction métier | Administrateur / QA | Jeu de tests d’altération et rapprochement événements/source |
| GO-09 | Compte utilisateur, profil, permissions et licence testés pour autorisation et refus | Administrateur / sécurité | Matrice de rôles, réponses API, ticket d’approbation |
| GO-10 | Procédure d’ouverture, clôture, incident MCF, inventaire et reprise approuvée par les métiers | Responsable opérationnel | Procédure datée et preuve de formation |

Un voyant MCF « connecté », une chaîne cryptographique valide ou un test unitaire isolé ne remplace aucune de ces preuves.

## 12. Rapprochements opératoires détaillés

### Rapprochement facture / paiement

Pour chaque facture sélectionnée ou pour l’ensemble de la journée, contrôler :

- le nombre de factures par type et par statut ;
- le total TTC par facture face à la somme des montants payés ;
- les paiements par mode (espèces, chèque, virement, carte bancaire, Mobile Money, crédit) ;
- les références de transaction et pièces de caisse ;
- les factures avec paiement nul, absent, partiel ou excédentaire ;
- les factures certifiées dont le document PDF est absent ou différent ;
- les avoirs, duplicatas, acomptes et opérations d’export dans des rapprochements séparés.

Le formulaire affiche les écarts « reste à payer » et « excédent », et le modèle interdit un paiement individuel nul ou négatif. Cela ne prouve pas l’existence d’un contrôle serveur d’égalité entre le total TTC et la somme des paiements : traiter cette égalité comme un contrôle indépendant et suivre le cas `INV-06` du plan de test.

### Rapprochement facture / stock

Pour les articles physiques, rapprocher chaque ligne vendue avec la sortie et chaque avoir pertinent avec le retour correspondant. Contrôler l’ordre chronologique, la quantité avant/après, la référence de facture, l’unité et le motif d’ajustement. Les types de mouvement connus sont `IN`, `OUT`, `RETURN` et `ADJUST`. Toute modification ou suppression d’un mouvement déjà utilisé doit être approuvée et accompagnée d’une trace de correction.

### Rapprochement clôture X/Z

1. Exporter/lister toutes les factures de la période et noter l’heure de début/fin effective.
2. Recalculer indépendamment les totaux par type, taxe et mode de paiement à partir des données source.
3. Comparer le nombre et les montants de factures aux rapports X et Z et au PDF archivé.
4. Vérifier la séquence Z, la date de génération, les opérations après clôture et les tentatives de génération rejetées.
5. Signer le rapprochement ; documenter tout écart non résolu.

Le code actuel calcule les rapports et le PDF dans l’application, mais l’état des lieux relève encore des écarts de structure et d’agrégation. N’utiliser les totaux du rapport comme seule pièce de rapprochement qu’après validation de sa conformité.

## 13. Checklist d’administration des accès

À chaque arrivée, changement de rôle, départ, et revue hebdomadaire :

- associer le compte à une personne et un profil approuvés ;
- vérifier le rattachement du profil au contribuable attendu ;
- appliquer uniquement les permissions nécessaires à la fonction ;
- distinguer droits de lecture, création, modification, certification, suppression et administration lorsqu’ils existent ;
- vérifier les protections API, pas uniquement la présence/absence d’un bouton ;
- contrôler les comptes partagés, désactivés, orphelins et permissions globales ;
- révoquer les sessions et documenter l’approbation du retrait ;
- conserver le demandeur, l’approbateur, la date et le résultat.

L’accès au menu **Certification MCF** ne doit pas être interprété comme une autorisation de certifier une facture : l’endpoint de certification vérifie une permission dédiée.

## 14. Escalade, preuves et clôture d’un incident

1. **Détecter :** relever l’horodatage avec fuseau, le compte et l’objet concerné.
2. **Contenir :** suspendre uniquement l’opération affectée ; éviter les répétitions qui pourraient créer des doublons ou clôtures supplémentaires.
3. **Préserver :** enregistrer ID de facture/rapport, message exact, statut avant/après, référence MCF, journal associé et copie du PDF si disponible.
4. **Notifier :** ouvrir un ticket restreint contenant le contexte minimal ; masquer secrets, identifiants de session et données personnelles non nécessaires.
5. **Résoudre :** faire approuver une correction ou un avoir par le responsable habilité ; ne pas effacer ni réécrire les preuves.
6. **Clore :** documenter l’analyse de cause, la correction, le contrôle de non-récurrence et l’approbation de clôture.

La conservation, l’accès aux preuves et la purge doivent suivre la politique de sécurité et les obligations légales de l’organisation. Aucune durée n’est prescrite par ce manuel.
