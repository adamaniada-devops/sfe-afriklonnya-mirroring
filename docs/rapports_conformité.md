# Analyse de conformité du SFE Afrik Lonnya par rapport aux spécifications techniques DGI

**Date :** Septembre 2026
**Objet :** Vérification de la conformité du code source du SFE (dev.backend) aux spécifications techniques des Systèmes de Facturation d'Entreprise (SFE) du Burkina Faso.  
**Précision :** Les références aux articles de loi et aux sections des spécifications sont indiquées pour chaque point.

---

## Synthèse générale

Le code couvre une partie importante des exigences fonctionnelles (entités, CRUD, facturation, rapports, journal, MCF), mais **il n’est pas entièrement conforme aux spécifications SFE**. Plusieurs exigences obligatoires sont absentes, incomplètes ou mal implémentées, notamment sur l’ISF, les calculs TVA/PSVB, les mentions légales de facture, les rapports et la gestion des quantités.

---

## 1. Points déjà conformes (implémentés correctement)

### 1.1 Entités et modèles de données

- **Types de factures** : `InvoiceType` avec FV, FT, FA, EV, ET, EA (mapping dans `InvoiceCertifyAndDuplicateService`).  
  *Références :* Spécifications SFE §2.7, §2.8.
- **Duplicata** : `Invoice.duplicate`, `originalInvoiceNumber`, méthode `markInvoiceAsDuplicate`.  
  *Références :* Spécifications SFE §2.11.
- **Clients** : `CustomerType` (CC, PM, PP, PC), validation IFU conditionnelle dans `Customer`.  
  *Références :* Spécifications SFE §2.14, Annexe « Types du client ».
- **Articles** : `Item` avec code, désignation, type (`ItemType`), unité, prix HT, groupe de taxe, taxe spécifique, stock.  
  *Références :* Spécifications SFE §2.19, Annexe « Types d’article ».
- **Groupes de TVA** : initialisation des 16 groupes A à P dans `TaxGroupInitializer`.  
  *Références :* Spécifications SFE §2.15.
- **Groupes PSVB** : initialisation des 4 groupes A à D dans `WithholdingTaxGroupInitializer`.  
  *Références :* Spécifications SFE §2.16.
- **Paiements** : entité `Payment` avec mode, montant, référence, banque.  
  *Références :* Spécifications SFE §2.21.
- **Journal électronique** : entité `ElectronicJournal` + service `ElectronicJournalV1Service` avec chaînage SHA-256.  
  *Références :* Spécifications SFE §2.23, Arrêté 2025-0047 Art. 23.
- **Configuration MCF** : `McfConfig` avec mode série/réseau, paramètres de port.  
  *Références :* Spécifications SFE §2.26, Spécifications SECeF §2.1.8.
- **Paramètres système** : `SystemParameter` pour séquences Z/A et dates.  
  *Références :* Spécifications SFE §4.1, §4.2.
- **Compteurs** : `Counter`, `CounterService`, format `(CPIT)/(FDOC)(ITL)`.  
  *Références :* Spécifications SECeF §2.10.4, §2.12.

### 1.2 Services métier

- **Certification MCF** : `InvoiceCertifyAndDuplicateService.certifyInvoice` appelle le MCF, récupère les éléments de sécurité et surcharge les compteurs.  
  *Références :* Spécifications SECeF §2.10.2, §2.10.3.
- **Calculs de facture** : `InvoiceCalculationService` gère HT/TTC, remises, TVA, arrondis.  
  *Références :* Spécifications SFE §6.1 à §6.10.
- **Rapports X, Z, A** : `ReportService` génère les rapports, gère les séquences Z/A et journalise.  
  *Références :* Spécifications SFE §4, §5.
- **Stocks** : `StockMovementV1Service` avec entrées/sorties/ajustements et historique.  
  *Références :* Spécifications SFE §2.20.
- **Contrôle d’accès** : permissions `SFE_*` et `@PreAuthorize` dans les contrôleurs.  
  *Références :* Arrêté 2025-0047 Art. 23 (sécurisation).
- **Initialisation** : `CustomDataInitializer` orchestre les initialisations.  
  *Références :* Spécifications SFE §2.35.

### 1.3 Facture et mentions

- **Mentions dynamiques PDF** : `InvoicePdfService` gère DUPLICATA, FACTURE D’AVOIR, EXPORTATION, D’ACOMPTE, timbre quittance.  
  *Références :* Loi de finances 2025 Art. 564, Spécifications SFE §3.f à §3.i.
- **Éléments de sécurité** : affichage code SECEF, NIM, compteurs, date/heure MCF, QR code.  
  *Références :* Spécifications SECeF §2.10.3.
- **Comptes bancaires, régime d’imposition** : présents dans le PDF.  
  *Références :* Spécifications SFE §3.j, §3.k.
- **Mode de prix** : `PriceMode` HT/TTC précisé sur la facture.  
  *Références :* Spécifications SFE §6.3, §6.4.
- **Validation montants** : `validateInvoiceAmounts` interdit les totaux TTC ≤ 0 et lignes TTC ≤ 0.  
  *Références :* Spécifications SFE §2.24, §2.25.

---

## 2. Points manquants ou incomplets (non conformes)

### 2.1 ISF et homologation SFE

- **ISF absent** : aucune entité ni configuration ne stocke l’Identifiant de Système de Facturation (ISF) attribué par la DGI. `SystemInfo.isf` existe mais n’est pas renseigné correctement.  
  *Références :* Arrêté 2025-0047 Art. 9 (attestation avec ISF), Art. 15 (commercialisation réservée aux SFE homologués), Spécifications SFE §2.3.
- **Utilisation erronée** : dans `InvoicePdfMapperService`, `isf` est rempli avec `taxpayer.getIfu()` au lieu de l’ISF du SFE.  
  *Références :* Spécifications SFE §3.x (ISF sur facture).
- **Homologation SFE** : `LicenseEntity` concerne des licences commerciales, pas l’attestation de conformité SFE avec ISF.  
  *Références :* Arrêté 2025-0047 Art. 4 à 13.

### 2.2 Calculs et décimales

- **Quantités** : les spécifications exigent jusqu’à **3 décimales** après la virgule (6.1). Le code utilise `scale = 4` (`InvoiceLine.quantity`, `InvoiceCalculationService`).  
  *Références :* Spécifications SFE §6.1.
- **TVA par groupe de taxation** : les spécifications demandent un calcul par groupe de taxation, avec montant taxable + taxe = total, et arrondi supérieur (6.6, 6.7). Le code calcule **ligne par ligne**, pas par groupe de taxation.  
  *Références :* Spécifications SFE §6.6, §6.7.
- **Taxe spécifique en mode TTC** : en mode TTC, la taxe spécifique n’est pas intégrée à la base TVA (6.9). Le code l’ignore dans la branche TTC.  
  *Références :* Spécifications SFE §6.9.
- **PSVB** : le calcul du PSVB est **commenté** dans `InvoiceCalculationService.calculatePSVB`. Aucun champ `psvbAmount` dans `Invoice`. Non conforme à 6.10.  
  *Références :* Spécifications SFE §6.10.
- **Total facture = somme des paiements** : aucune validation (2.22).  
  *Références :* Spécifications SFE §2.22.

### 2.3 Mentions légales de facture

- **Adresse cadastrale** : le PDF n’affiche pas les références cadastrales `SSSS LLL PPPP` du point de vente (3.c). `PointOfSale.getFormattedCadastralAddress()` existe mais n’est pas utilisé dans le PDF.  
  *Références :* Spécifications SFE §3.c.
- **Contacts entreprise** : téléphone et email de l’entreprise absents du PDF (3.d).  
  *Références :* Spécifications SFE §3.d.
- **Service des impôts** : la mention est codée en dur `"Central CDI"` dans le template PDF, non configurable (3.l, 2.34).  
  *Références :* Spécifications SFE §3.l, §2.34.
- **Détail par groupe de taxation** : le PDF n’affiche ni les totaux par groupe, ni les taux, ni les montants de taxe par groupe (3.o à 3.q).  
  *Références :* Spécifications SFE §3.o, §3.p, §3.q.
- **Remises / modifications de prix** : non affichées dans le tableau des lignes (3.n).  
  *Références :* Spécifications SFE §3.n.
- **Taxe spécifique** : non affichée sur la facture (3.v, 6.8).  
  *Références :* Spécifications SFE §3.v, §6.8.
- **Montant total en lettres** : `Invoice.totalAmountInWords` existe mais n’est pas affiché dans le PDF (3.t).  
  *Références :* Spécifications SFE §3.t.
- **Modes de paiement** : non affichés dans le PDF (3.u).  
  *Références :* Spécifications SFE §3.u.
- **Date/heure d’établissement** : non affichée dans le PDF (3.w).  
  *Références :* Spécifications SFE §3.w.
- **ISF** : affiché de manière incorrecte (voir 2.1).  
  *Références :* Spécifications SFE §3.x.

### 2.4 Rapports X, Z, A

- **Rapports X/Z** :
  - Le contenu ne ventile pas les groupes de taxation **par type de facture** (4.3.h).  
    *Références :* Spécifications SFE §4.3.h.
  - `isf` est rempli avec l’IFU du contribuable au lieu de l’ISF.  
    *Références :* Spécifications SFE §4.3.f.
  - `otherAdjustments` est toujours à zéro.  
    *Références :* Spécifications SFE §4.3.l.
- **Rapport A** :
  - Ne contient pas les **montants collectés** par article (5.1).  
    *Références :* Spécifications SFE §5.1.
  - Pas de catégorie d’article.  
    *Références :* Spécifications SFE §5.2.f.
  - `isf` incorrect.  
    *Références :* Spécifications SFE §5.2.e.
- **Consultation rapport** : `ReportV1Controller.getReport` lève `UnsupportedOperationException`.  
  *Références :* Spécifications SFE §4, §5 (consultation non spécifiée mais nécessaire).
- **Génération A** : un seul A par jour, mais la spécification parle de depuis le précédent A ; le code limite à la journée.  
  *Références :* Spécifications SFE §5.1.

### 2.5 Journal électronique

- **Écriture asynchrone** : `logEventAsync` peut échouer silencieusement ou ne pas être exécutée dans la même transaction. Risque de non-conformité sur l’inaltérabilité.  
  *Références :* Arrêté 2025-0047 Art. 23 (inaltérabilité), Spécifications SFE §2.23.
- **Code SECEF/DGI** : journalisé seulement à la certification, pas systématiquement pour toutes les factures.  
  *Références :* Spécifications SFE §2.23.
- **Rapports** : journalisation présente, mais le snapshot est un `Map` partiel.  
  *Références :* Arrêté 2025-0047 Art. 23 (traçabilité).

### 2.6 Communication MCF et surveillance

- **Protocole MCF** : `McfCommunicationV1Service` implémente un protocole binaire maison (STX, commande, LRC, ETX). Le protocole officiel DGI n’est pas fourni, donc **non vérifiable** ; risque de non-conformité.  
  *Références :* Spécifications SECeF §2.1.8, §2.1.9 (protocole défini par l’Administration).
- **QR code** : validation trop faible (`startsWith("BFSECEF;")`). Le format exact du QR code de facture n’est pas contrôlé (2.30).  
  *Références :* Spécifications SFE §2.30, Spécifications SECeF §2.1.4 (format QR).
- **Surveillance MCF > 7 jours** : aucune implémentation de l’information quotidienne à l’utilisateur si le MCF n’a pas été connecté à l’Administration depuis plus de 7 jours (2.31).  
  *Références :* Spécifications SFE §2.31.
- **Identité des données MCF / facture** : pas de garantie que les données imprimées et échangées avec le MCF sont strictement identiques (2.4).  
  *Références :* Spécifications SFE §2.4.

### 2.7 Gestion des stocks et inventaire

- **Rapport d’inventaire indépendant** : non implémenté (2.20). Le rapport A donne une quantité en stock, mais pas un état d’inventaire complet.  
  *Références :* Spécifications SFE §2.20.
- **Dépôts et retraits de numéraires** : aucune entité ni service (2.13).  
  *Références :* Spécifications SFE §2.13.

### 2.8 Numérotation et séries

- **Série ininterrompue** : `computeNextInvoiceNumber` se base sur les factures non supprimées (`@Where is_deleted = false`). Une facture soft-deleted peut provoquer une réutilisation de numéro, ce qui viole l’exigence de série ininterrompue (2.18).  
  *Références :* Spécifications SFE §2.18.
- **RRR** : la référence `"RRR"` pour remise/ristourne/rabais n’est pas gérée automatiquement (2.29).  
  *Références :* Spécifications SFE §2.29, Annexe « Nature de facture d’avoir ».

### 2.9 Types d’articles et commentaires

- **Type d’article obligatoire** : `InvoiceLine.itemType` est nullable. La spécification impose un type d’article (2.19).  
  *Références :* Spécifications SFE §2.19, Annexe « Types d’article ».
- **Lignes de commentaires** : le code permet une liste, mais ne garantit pas la possibilité d’en inscrire **au moins 8** avec les codes/labels prévus (2.27). Les tables de paramétrage des commentaires ne sont pas initialisées.  
  *Références :* Spécifications SFE §2.27, Annexe « Lignes de commentaires ».

### 2.10 Configuration et paramétrage

- **Tableaux de paramétrage** : les types de client, types d’article, natures d’avoir, lignes de commentaire ne sont pas tous configurables via API (2.35). Certains sont des enums figés.  
  *Références :* Spécifications SFE §2.35.
- **Port MCF** : configurable via `McfConfig`, mais pas de validation de la présence quotidienne.  
  *Références :* Spécifications SFE §2.31, §2.26.

### 2.11 Contrôles métier

- **Facture sans article identifié** : `InvoiceLine` exige `itemCode` et `itemDesignation`, mais pas d’`Item` associé. La spécification demande d’identifier les articles (2.6). Risque de contournement.  
  *Références :* Spécifications SFE §2.6.
- **Annulation/correction** : pas d’exigence d’impression des détails avant correction (proche UF 3.6, mais non implémenté pour SFE).  
  *Références :* Spécifications SECeF §3.6 (UF), par extension SFE.
- **Montant article ≤ 0** : `validateInvoiceAmounts` vérifie `lineAmountTTC > 0`, mais pas le montant HT ni la quantité. La quantité est validée dans `InvoiceLine.validate`.  
  *Références :* Spécifications SFE §2.25.

---

## 3. Recommandations prioritaires

1. **Créer une configuration ISF** : entité `SfeConfig` ou paramètre système `ISF`, l’utiliser partout (PDF, rapports, journal).  
   *Articles concernés :* Arrêté 2025-0047 Art. 9, Art. 15 ; Spécifications SFE §2.3, §3.x, §4.3.f, §5.2.e.
2. **Corriger les calculs** :
   - Quantités sur 3 décimales.  
     *Article :* Spécifications SFE §6.1.
   - TVA par groupe de taxation, avec arrondi supérieur.  
     *Articles :* Spécifications SFE §6.6, §6.7.
   - Intégrer la taxe spécifique en mode TTC.  
     *Article :* Spécifications SFE §6.9.
   - Implémenter le PSVB (champ `psvbAmount`, calcul sur TTC, affichage).  
     *Article :* Spécifications SFE §6.10.
3. **Compléter le PDF** : adresse cadastrale, contacts, service des impôts configurable, détail par groupe de taxation, remises, taxe spécifique, total en lettres, modes de paiement, date/heure, ISF correct.  
   *Articles :* Loi de finances 2025 Art. 564 ; Spécifications SFE §3.a à §3.z.
4. **Renforcer les rapports** : ventilation par type de facture et groupe de taxation, montants collectés dans A, ISF correct, consultation des rapports.  
   *Articles :* Spécifications SFE §4.3, §5.1, §5.2.
5. **Sécuriser la numérotation** : ne pas réutiliser les numéros des factures soft-deleted ; gérer RRR.  
   *Articles :* Spécifications SFE §2.18, §2.29.
6. **Implémenter la surveillance MCF** : vérification quotidienne de la connexion > 7 jours.  
   *Article :* Spécifications SFE §2.31.
7. **Ajouter les fonctionnalités manquantes** : dépôts/retraits numéraires, rapport d’inventaire indépendant, validation somme paiements = total TTC.  
   *Articles :* Spécifications SFE §2.13, §2.20, §2.22.
8. **Revoir le protocole MCF** : se conformer strictement au protocole officiel DGI et au format QR code.  
   *Articles :* Spécifications SECeF §2.1.8, §2.1.9, §2.1.4 ; Spécifications SFE §2.30.
9. **Rendre le journal électronique fiable** : écriture synchrone ou transactionnelle pour les événements critiques, journalisation systématique du Code SECEF/DGI.  
   *Articles :* Arrêté 2025-0047 Art. 23 ; Spécifications SFE §2.23.
10. **Rendre configurables les tableaux de paramétrage** : types client, types article, natures avoir, lignes de commentaire.  
    *Article :* Spécifications SFE §2.35.

---

## 4. Conclusion

En l’état, le SFE est **partiellement conforme** mais ne peut pas être présenté à l’homologation sans corriger les points bloquants ci-dessus, en particulier l’ISF, les calculs TVA/PSVB, les mentions légales de facture et les rapports.

---









































