# Tableau de conformité des spécifications techniques

**Produit examiné :** SFE Afrik Lonnya  
**Date de révision documentaire :** À renseigner lors de la validation  
**Base :** état des lieux existant dans [`rapports_conformité.md`](../rapports_conformité.md), parcours de l’interface et éléments du code consultés dans le dépôt.

> **Avertissement :** il s’agit d’une auto-évaluation documentaire, non d’un audit indépendant ni d’une décision d’homologation. Les références d’articles ci-dessous reprennent les références citées dans le rapport du projet ; elles doivent être vérifiées contre les textes officiels applicables avant transmission à une autorité. « Implémenté » signifie qu’un élément est signalé ou visible dans le projet, pas que sa conformité réglementaire est démontrée. Aucun statut « conforme » n’est attribué.

## Légende

| État | Sens |
|---|---|
| **Présent, à démontrer** | La fonction ou structure existe selon le projet ; tests, preuves opérationnelles et validation réglementaire restent requis |
| **Partiel / à corriger** | Fonction existante mais écart ou donnée manquante signalé |
| **Non démontré / à confirmer** | Preuve insuffisante dans les éléments examinés ou dépendance à un protocole/texte externe |
| **Écart signalé** | L’état des lieux existant identifie explicitement une fonction manquante ou une non-conformité |

## Matrice

| Domaine | Référence citée dans le projet | État constaté | Éléments projet / observations | Action ou preuve requise |
|---|---|---|---|---|
| Identifiant du SFE (ISF) et homologation | Arrêté 2025-0047, art. 4–15 ; spécifications SFE §2.3, §3 | **Écart signalé** | Le rapport relève que l’ISF n’est pas configuré correctement, qu’il peut être remplacé par l’IFU et que la licence commerciale n’est pas une attestation d’homologation. | Définir la source officielle de l’ISF, la renseigner et vérifier son usage dans facture, rapport et dossier d’homologation. Obtenir l’attestation requise. |
| Types de facture | SFE §2.7–2.8 | **Présent, à démontrer** | L’application comporte FV, FT, FA, EV, ET et EA. | Tester les règles, mentions, enchaînements et données obligatoires propres à chaque type. |
| Duplicata | SFE §2.11 | **Présent, à démontrer** | Le projet comporte un état/indicateur duplicata et le PDF de facture est conditionné par la certification ou le duplicata. | Vérifier les marquages, la référence à l’original et l’absence d’altération du document source. |
| Clients et IFU | SFE §2.14 et annexe types client | **Présent, à démontrer** | Types de clients et validation conditionnelle sont recensés dans le rapport existant. | Tester les types de clients et les champs requis selon la réglementation applicable. |
| Articles, quantités et unités | SFE §2.19, §6.1 | **Partiel / à corriger** | Catalogue d’articles présent ; rapport existant signale une précision à 4 décimales au lieu des 3 décimales requises selon le texte cité. | Fixer/valider l’échelle admise, refuser les décimales excédentaires et tester les arrondis. |
| TVA et calcul des montants | SFE §6.1–6.9 | **Écart signalé** | Calcul de facture présent ; le rapport relève le calcul par ligne au lieu du calcul par groupe, des écarts d’arrondi et un traitement incomplet de la taxe spécifique en mode TTC. | Refaire les calculs de référence sur les cas réglementaires et confronter le résultat à des exemples approuvés. |
| Prélèvement à la source (PSVB) | SFE §6.10 | **Écart signalé** | Le rapport indique que le calcul PSVB est commenté/incomplet et que le total dédié manque sur la facture. | Implémenter le calcul selon les règles applicables, son stockage, l’affichage et les tests HT/TTC. |
| Paiements et montant total | SFE §2.21–2.22 | **Partiel / à corriger** | Les paiements sont représentés dans le modèle ; le rapport relève l’absence de validation de l’égalité entre le total facture et la somme des paiements. | Ajouter les contrôles sur paiements partiels, excédentaires, multiples et modes de paiement. |
| Mentions légales de la facture | SFE §3.a–3.z ; loi de finances 2025 art. 564 (référence projet) | **Partiel / à corriger** | Un PDF de facture est généré ; le rapport relève notamment des omissions de contacts, adresse cadastrale, détail de taxe, remises, taxe spécifique, total en lettres, modes de paiement, date/heure et ISF. | Constituer une grille de mentions obligatoire à partir du texte officiel ; tester chaque champ sur le PDF généré. |
| Données de sécurité et QR code | SFE §2.30 ; SECeF §2.1.4, §2.10.3 | **Non démontré / à confirmer** | Des éléments de sécurité et un QR code sont prévus ; le rapport signale une validation de format insuffisante. | Comparer le contenu/format du QR à l’annexe officielle et vérifier les données sur le PDF final. |
| Communication et protocole MCF | SECeF §2.1.8–2.1.9 | **Non démontré / à confirmer** | Un service de communication MCF existe, mais le rapport indique que le protocole officiel n’est pas fourni et que le protocole implémenté ne peut donc pas être validé. | Obtenir la spécification et les vecteurs de test officiels ; faire valider l’interopérabilité avec le matériel/MCF homologué. |
| Surveillance de la connexion MCF | SFE §2.31 | **Écart signalé** | L’état MCF est affiché/rafraîchi ; le rapport relève l’absence de l’alerte quotidienne exigée en cas de connexion non établie depuis plus de 7 jours. | Implémenter et tester le contrôle temporel, la notification et la persistance de la dernière communication reconnue. |
| Journal électronique / inaltérabilité | SFE §2.23 ; arrêté 2025-0047 art. 23 | **Partiel / à corriger** | Un journal avec chaîne SHA-256 et commande de vérification sont présents ; le rapport signale les risques d’écriture asynchrone et la couverture incomplète de certains événements. | Démontrer la complétude, l’ordre, l’atomicité et la résistance à l’altération par tests et audit des événements requis. |
| Rapports X et Z | SFE §4.3 | **Partiel / à corriger** | Génération, séquences et journalisation présentes ; le rapport relève notamment l’ISF, la ventilation par type de facture/groupe de taxe et les ajustements. | Comparer le contenu généré à la structure officielle ; couvrir périodes, types, taxes, annulations et cas sans facture. |
| Rapport A | SFE §5.1–5.2 | **Partiel / à corriger** | Génération et séquence présentes ; écarts relevés sur montants collectés, catégorie d’article, ISF et période couverte. | Vérifier les champs requis et le calcul « depuis le rapport A précédent » avec des jeux de données contrôlés. |
| Consultation / PDF des rapports | SFE §4–5 | **Présent, à démontrer** | API de génération, consultation par identifiant et téléchargement PDF sont présents dans le projet. | Vérifier les droits, l’isolation par contribuable, le contenu, l’intégrité et l’archivage du PDF. |
| Continuité des numéros de facture | SFE §2.18 | **Écart signalé** | Le rapport signale un risque de réutilisation de numéros si une facture supprimée logiquement n’est pas prise en compte dans la séquence. | Prouver l’unicité et l’absence de réutilisation après suppression, échec, reprise et concurrence. |
| Avoirs / RRR | SFE §2.29 et annexe nature d’avoir | **Écart signalé** | Le rapport indique que le cas RRR n’est pas géré automatiquement. | Implémenter puis tester les natures d’avoir, le lien avec l’original et les calculs correspondants. |
| Mouvements de stock / inventaire | SFE §2.20 | **Partiel / à corriger** | Le projet inclut des mouvements de stock ; le rapport indique qu’un rapport d’inventaire indépendant n’est pas démontré. | Tester la cohérence facture/avoir/mouvement et produire/valider le mécanisme d’inventaire exigé. |
| Dépôts et retraits de numéraire | SFE §2.13 | **Écart signalé** | Le rapport existant ne relève pas d’entité/service correspondant. | Confirmer l’applicabilité au système et implémenter les opérations et traces si requises. |
| Lignes de commentaires | SFE §2.27 et annexe | **Non démontré / à confirmer** | L’existence de commentaires est signalée, mais le nombre minimal et les codes/labellés ne sont pas démontrés. | Comparer les choix disponibles à l’annexe officielle et tester les limites minimales. |
| Paramètres et référentiels | SFE §2.35 | **Partiel / à corriger** | Les groupes de taxes sont présents ; le rapport relève que certains référentiels sont figés/enums et ne sont pas tous administrables. | Établir la liste officielle des référentiels paramétrables et prouver que les mises à jour autorisées sont maîtrisées. |
| Autorisations et protection des accès | Arrêté 2025-0047 art. 23 (référence projet) | **Présent, à démontrer** | Les permissions par profil et les contrôles d’accès sont présents dans l’interface et l’API. | Vérifier chaque opération côté serveur avec utilisateur autorisé/non autorisé, et tester l’isolation entre contribuables. |
| Licence d’utilisation | Règles d’accès applicatives | **Présent, à démontrer** | Contrôle de validité de licence observé dans le service d’accès ; une suite de tests du dépôt couvre des cas de licence. Ce contrôle ne remplace pas l’homologation du SFE. | Tester activation, expiration, révocation, limites d’accès et comportement des sessions selon les règles de production. |

## Conclusion et conditions de sortie

Le dossier permet de conclure uniquement que plusieurs fonctions de gestion existent et que des écarts réglementaires ont été consignés dans le projet. Il ne permet pas de déclarer le produit entièrement conforme ni homologué.

Avant toute déclaration externe :

1. confirmer la version réglementaire applicable et les références officielles ;
2. faire corriger les écarts signalés et actualiser ce tableau à partir du code et des essais ;
3. joindre les résultats de tests, exemples de PDF, journaux, preuves MCF et documents d’homologation ;
4. faire relire/valider le dossier par les personnes compétentes et l’autorité concernée.

Voir aussi les [cas de test](./cas-de-test-sfe.md) proposés pour établir les preuves.

## Référentiel documentaire examiné

Les documents suivants sont présents dans `docs/sfe_docs/`. Leurs intitulés sont retranscrits ci-dessous ; la matrice ne prétend pas remplacer l’analyse intégrale de leur texte, annexes et versions officielles.

1. **Spécifications techniques des systèmes de facturation d’entreprise.pdf** — référence principale SFE. La page de garde visible porte une note de service datée du 29 décembre 2025 et le sujet « spécifications techniques des systèmes de facturation d’entreprise ».
2. **Spécifications techniques des systèmes électroniques certifiés de facturation.pdf** — références complémentaires concernant SECeF/MCF.
3. **FEC - Specifications techniques - Annexe Protocoles MCF-SFE v1.1.pdf** — annexe de protocole MCF-SFE v1.1 ; toute compatibilité doit être prouvée contre ses trames et règles officielles complètes.
4. **Procedure d'homologation des UF, MCF et SFE.pdf** — procédure à consulter pour le dossier et l’homologation ; une licence logicielle commerciale n’est pas assimilée à une attestation d’homologation.
5. **FEC Sensibilisation SFE partagé.pdf** — support d’information, à distinguer des spécifications opposables.

Le tableau source du projet, daté septembre 2026, est un diagnostic à revalider : il contient certaines affirmations obsolètes par rapport au code actuel. En particulier, `GET /v1/reports/{id}` est implémenté et consulte un rapport avec contrôle d’appartenance au contribuable dans le `ReportService` actuellement examiné. Ne pas reprendre sans vérification les anciennes conclusions affirmant que cet endpoint lève systématiquement `UnsupportedOperationException`.

## Matrice détaillée par exigences et preuves attendues

La colonne « statut code consulté » indique la présence/absence apparente lors de l’inspection documentaire ; elle ne vaut pas test exécuté. Les références de paragraphes sont celles reportées dans l’analyse de septembre 2026 et doivent être rapprochées du texte officiel paginé.

| Réf. | Contrôle / exigence à démontrer | Statut code consulté | Preuve de validation attendue | Cas de test |
|---|---|---|---|---|
| §2.1 | Mode de fonctionnement et caractéristiques générales du système | Non démontré | Description de configuration effective, version et scénario d’exploitation | CFG-01 |
| §2.2 | Identification cohérente de l’organisation / établissement | À confirmer | Comparaison base, configuration, facture et rapport | CFG-02 |
| §2.3 | Attribution et persistance de l’ISF du système | Écart signalé | Valeur autorisée, source traçable et distinction de l’IFU | DOC-02 |
| §2.4 | Identité entre données transmises au MCF et données imprimées | Non démontré | Comparaison déterministe des payloads, réponse MCF et PDF | MCF-04 |
| §2.5 | Archivage et disponibilité des données à contrôler | À confirmer | Procédure d’archivage, recherche et restitution testées | OPS-04 |
| §2.6 | Identification de chaque article/ligne de facture | Partiel | Article référencé et code/désignation figés dans l’historique de facture | INV-17 |
| §2.7–2.8 | Types et caractéristiques des factures | Présent, couverture à démontrer | Jeu de documents approuvés pour les six types | INV-18 |
| §2.9–2.10 | Règles relatives aux opérations/documentation associées | Non démontré dans le rapport | Revue paragraphe par paragraphe avec lien vers code et preuve d’essai | DOC-09 |
| §2.11 | Duplicata et référence du document d’origine | Partiel | PDF duplicata comparé à l’original et trace d’audit | INV-11 |
| §2.12 | Enchaînement et circonstances d’émission des documents | À confirmer | Procédure métier et séquence complète de cas de bout en bout | INV-19 |
| §2.13 | Dépôts/retraits de numéraire et mouvements associés | Écart signalé | Écran/API, écritures de caisse, contrôle de droits et rapprochement | CASH-01 |
| §2.14 | Type client et règles d’identification | Présent, couverture à démontrer | Cas CC/PM/PP/PC et champs IFU applicables | CUST-01 |
| §2.15 | Groupes de TVA et paramètres correspondants | Présent, validation à démontrer | Table des groupes contre annexe officielle, valeurs approuvées | TAX-01 |
| §2.16 | Groupes PSVB et taux applicables | Présent, calcul partiel | Référentiel signé et rapprochement du calcul sur chaque groupe | TAX-02 |
| §2.17 | Référentiels / configurations associés aux opérations | Partiel | Inventaire de toutes les valeurs, provenance et contrôle de modification | CFG-03 |
| §2.18 | Numérotation continue, unicité, traitement des suppressions | Écart signalé | Tests de répétition, suppression logique, reprise et concurrence | SEQ-01 |
| §2.19 | Type d’article, unité et désignation obligatoires | Partiel | Refus serveur d’un type absent ; codes/labels permis à jour | ITEM-01 |
| §2.20 | Mouvements de stock et inventaire physique | Partiel | Rapprochement entrée/vente/retour/ajustement et inventaire séparé | STOCK-04 |
| §2.21 | Types et pièces de paiement | Présent, contrôles à démontrer | Six modes, référence/banque, montant strictement positif | PAY-01 |
| §2.22 | Concordance total à payer et somme des paiements | Écart signalé | Refus ou traitement explicitement conforme des écarts ; tests unitaires/intégration | INV-06 |
| §2.23 | Journal électronique, chaînage, conservation et couverture événementielle | Partiel | Exhaustivité, invariance, ordre, transaction et tests d’altération | JOUR-03 |
| §2.24–2.25 | Conditions et limites de création/calcul des factures et lignes | Partiel | Tests de valeurs nulles, zéro, négatives, excessives et arrondis | INV-20 |
| §2.26 | Configuration matérielle / communication MCF | Partiel | Configuration série/réseau, paramètres erronés, reconnexion et traces | MCF-01 |
| §2.27 | Codes et disponibilité des lignes de commentaires | Partiel | Table officielle de huit lignes vérifiée sur interface, API et PDF | INV-21 |
| §2.28 | Données / règles du cycle de vie à vérifier dans la spécification | Non évalué séparément | Fiche d’analyse du paragraphe, module, preuve et propriétaire | DOC-09 |
| §2.29 | Nature RRR, remises/ristournes/rabais et opérations d’avoir | Écart signalé | Cas RRR et effets de stock/calcul/rapport contrôlés | INV-22 |
| §2.30 | Format et contenu du QR code | Partiel / format non validé | Validation syntaxique et sémantique par outil officiel | DOC-03 |
| §2.31 | Information utilisateur en cas de défaut de connexion > 7 jours | Écart signalé | Essai aux seuils J-1, J, J+1 et preuve de notification quotidienne | MCF-05 |
| §2.32–2.33 | Exigences du dispositif non isolées dans le diagnostic existant | Non évalué séparément | Revue sur la source officielle et état documenté par sous-exigence | DOC-09 |
| §2.34 | Paramètre/service des impôts et mentions associées | Écart signalé | Configuration non codée en dur, affichage contrôlé sur PDF | DOC-01 |
| §2.35 | Paramétrage des tableaux/référentiels prescrits | Partiel | Inventaire des valeurs configurables, rôles et historique de modification | CFG-03 |
| §3.a–3.b | Mentions d’identification/numérotation requises de la facture | Partiel | Contrôle de chaque mention sur PDF de chaque type | DOC-01 |
| §3.c–3.d | Point de vente/adresse cadastrale et coordonnées de l’entreprise | Écart signalé | Vérification des champs source et impression complète | DOC-01 |
| §3.e–3.m | Mentions commerciales, fiscales et administratives restantes | Non évalué champ par champ | Matrice officielle, obligatoire/conditionnelle, donnée source et résultat PDF | DOC-01 |
| §3.n | Remise/modification du prix | Écart signalé | Affichage de la base, du taux/valeur et de l’effet sur les totaux | DOC-01 |
| §3.o–3.q | Synthèse des bases et taxes par groupe | Écart signalé | Recalcul indépendant et comparaison par groupe sur facture PDF | TAX-03 |
| §3.r–3.s | Autres mentions liées au détail et au total | Non évalué champ par champ | Matrice officielle et revue de lisibilité | DOC-01 |
| §3.t–3.w | Total en lettres, paiement, taxe spécifique, date/heure | Écart signalé | PDF comparé aux entrées, aux paiements et à l’horodatage | DOC-01 |
| §3.x–3.z | ISF et dernières mentions obligatoires de la facture | Partiel / ISF incorrect signalé | Différencier ISF, IFU, NIM et version ; couvrir chaque type | DOC-02 |
| §4.1–4.2 | Paramètres de rapport, compteur et dernière période | Présent, séquence à tester | Persistance multi-jours, redémarrage et concurrence | REPORT-06 |
| §4.3 | Contenu détaillé du X/Z, taxes, types, ajustements et identification | Partiel | Comparaison champ à champ au format officiel et recalcul | REPORT-07 |
| §5.1–5.2 | Période, champs détaillés, catégories, montants et ISF du A | Partiel | Calcul depuis le dernier A et rapprochement article par article | REPORT-08 |
| §6.1–6.2 | Précision des quantités et des montants | Partiel | Trois décimales quantités et règle d’arrondi des montants sur limites | CALC-01 |
| §6.3–6.5 | Entrée HT/TTC et formules selon mode | Présent, résultat à valider | Références indépendantes, remises et montant final | CALC-02 |
| §6.6–6.7 | Agrégation par groupe et arrondi TVA | Écart signalé | Calcul sur ensemble des lignes d’un groupe, cas frontières | CALC-03 |
| §6.8–6.9 | Taxe spécifique et traitement en modes HT/TTC | Partiel | Factures comparatives, traitement base/taxe/total approuvé | CALC-04 |
| §6.10 | Base, taux, montant et affichage PSVB | Écart signalé | Calcul indépendant, stockage et présence dans facture/rapport | CALC-05 |
| SECeF §2.1.4 | Format du QR code officiel | Non démontré | Vecteurs QR officiels et résultat de lecture | DOC-03 |
| SECeF §2.1.8–2.1.9 | Protocole de communication officiel MCF | Non démontré | Trames officielles v1.1, cas nominaux et erreurs, validation externe | MCF-03 |
| SECeF §2.10.2–2.10.4, §2.12 | Certification, éléments de sécurité et compteurs | Présent, interopérabilité à démontrer | Réponse MCF connue, compteurs avant/après et facture certifiée | MCF-06 |
| Arrêté 2025-0047 art. 4–15 | Procédure d’attestation / homologation / ISF | Non démontré | Dossier officiel accepté ; preuves de versions homologuées | HOM-01 |
| Arrêté 2025-0047 art. 23 | Sécurisation et inaltérabilité | Partiel | Séparation des rôles, chaîne, complétude, absence d’UPDATE/DELETE | JOUR-02/03 |

## Registre de preuve à compléter

Pour transformer cette auto-évaluation en dossier auditable, renseigner chaque exigence :

| Champ obligatoire | À renseigner |
|---|---|
| Référence exacte | Document, version, page, paragraphe et, le cas échéant, article juridique |
| Interprétation approuvée | Texte de l’exigence et caractère obligatoire/conditionnel |
| Fonction / composant | Écran, API, classe, service, configuration ou procédure concerné |
| État confirmé | Implémenté, partiel, absent, non applicable (avec justification) |
| Risque et priorité | Impact métier/fiscal et échéance de correction |
| Vérification | Cas de test, environnement, résultat réel, date et exécutant |
| Éléments joints | PDF anonymisé, capture, rapport, réponse MCF, hash/log ou attestation |
| Responsable / validation | Propriétaire de correction et signature du valideur métier/conformité |

Tant que les champs ne sont pas renseignés et que les sources officielles n’ont pas été revues par les responsables, laisser le statut de la ligne **non démontré**.
