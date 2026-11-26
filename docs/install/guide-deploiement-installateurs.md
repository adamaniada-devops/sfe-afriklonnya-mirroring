# Guide de déploiement des installateurs natifs

Ce document détaille les étapes et les points essentiels à vérifier **après la génération des installateurs natifs** (Windows MSI, macOS DMG/PKG, Linux DEB/RPM) pour que l'application Spring Boot fonctionne correctement sur les machines cibles.

Le frontend Vue de production est embarqué dans les ressources statiques du backend. Une fois installé et démarré, le serveur Spring Boot fournit l'interface et les API sur son port HTTP ; l'utilisateur accède à l'interface avec un navigateur sur le poste, sans installer Node.js ni ouvrir un site hébergé.

Les paramètres du contribuable permettent de choisir séparément le modèle PDF des factures et celui des rapports (`Standard`, `Compact` ou `Moderne`), de définir une couleur de marque et un pied de page optionnel. Les aperçus fictifs utilisent les mêmes moteurs de rendu que les PDF finaux. Les PDF étant générés à la demande, le modèle sélectionné s'applique aussi lorsqu'un ancien document est téléchargé de nouveau.

---

## Table des matières

1. [Prérequis lors de la génération des installateurs](#1-prérequis-lors-de-la-génération-des-installateurs)
2. [Gestion des variables d’environnement](#2-gestion-des-variables-denvironnement)
3. [Dépendances externes : PostgreSQL et Redis](#3-dépendances-externes--postgresql-et-redis)
4. [Configuration spécifique dans les paquets](#4-configuration-spécifique-dans-les-paquets)
5. [Guide d'installation par plateforme](#5-guide-dinstallation-par-plateforme)
   - 5.1 [Windows](#51-windows-msi)
   - 5.2 [macOS](#52-macos-dmgpkg)
   - 5.3 [Linux (DEB/RPM)](#53-linux-debrpm)
6. [Test sur des machines propres](#6-test-sur-des-machines-propres)
7. [Mise en réseau et déploiement sur un serveur](#7-mise-en-réseau-et-déploiement-sur-un-serveur)
   - 7.1 [Configuration de l’application pour un accès réseau](#71-configuration-de-lapplication-pour-un-accès-réseau)
   - 7.2 [Ouverture des ports du pare-feu](#72-ouverture-des-ports-du-pare-feu)
   - 7.3 [Accès distant à PostgreSQL et Redis](#73-accès-distant-à-postgresql-et-redis)
   - 7.4 [Utilisation d’un proxy inverse (optionnel mais recommandé)](#74-utilisation-dun-proxy-inverse-optionnel-mais-recommandé)
   - 7.5 [Sécurisation avec HTTPS](#75-sécurisation-avec-https)
8. [Gestion des versions et mises à jour](#8-gestion-des-versions-et-mises-à-jour)
9. [Documentation utilisateur](#9-documentation-utilisateur)
10. [Conclusion](#10-conclusion)

---

## 1. Prérequis lors de la génération des installateurs

Avant même de penser au déploiement, assurez-vous que les paquets générés sont complets et autonomes.

### 1.1. JAR exécutable

Le fichier JAR produit par Maven doit être **exécutable** (contenant le manifest avec `Main-Class` et toutes les dépendances).  
Vérifiez que le `pom.xml` utilise le plugin Spring Boot avec `repackage` :

```xml
<plugin>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-maven-plugin</artifactId>
    <executions>
        <execution>
            <goals>
                <goal>repackage</goal>
            </goals>
        </execution>
    </executions>
</plugin>
```

### 1.2. Ressources embarquées

Les fichiers de clés référencés via `classpath:` doivent être présents dans le JAR.  
Vérifiez qu'ils sont bien dans `src/main/resources/keys/` :

- `private_key.pem`
- `public_key.pem`
- `afriklonnya_sfe_licences_private_key.pem`
- `afriklonnya_sfe_licences_public_key.pem`

Commande de contrôle :

```bash
jar tf target/afriklonnya-sfe-backend-1.0.0.jar | grep keys
```

Si les clés sont absentes, l'application échouera au démarrage (erreur de chargement JWT ou licence).

### 1.3. Runtime Java inclus

`jpackage` inclut par défaut un **runtime Java personnalisé** basé sur le JDK utilisé.  
Cela garantit que l'application fonctionne sans installation préalable de Java sur la machine cible.  
Les paquets seront plus volumineux, mais évitent les problèmes de compatibilité.

---

## 2. Gestion des variables d’environnement

L'application charge les paramètres depuis un fichier `.env` (via la bibliothèque Dotenv) ou depuis les variables d'environnement système.  
**Le fichier `.env` n'est pas inclus dans les installateurs générés par `jpackage`.**

### 2.1. Variables requises

| Variable          | Description                                | Exemple                                   |
|-------------------|--------------------------------------------|-------------------------------------------|
| `SERVER_PORT`     | Port HTTP de l'application                 | `8099`                                    |
| `DB_URL`          | URL JDBC de PostgreSQL                     | `jdbc:postgresql://localhost:5432/afriklonnya_sfe_db` |
| `DB_USERNAME`     | Utilisateur PostgreSQL                     | `afriklonnya_sfe_user`                    |
| `DB_PASSWORD`     | Mot de passe PostgreSQL                    | `********`                                |
| `REDIS_HOST`      | Hôte Redis                                 | `localhost`                               |
| `REDIS_PORT`      | Port Redis                                 | `6379`                                    |
| `REDIS_PASSWORD`  | Mot de passe Redis (peut être vide)        | ``                                        |
| `REDIS_TIMEOUT`   | Timeout Redis (ex. `2000ms`)               | `2000ms`                                  |

Si vous activez la licence privée, `license.load-private-key` et les chemins des clés peuvent aussi être définis.

### 2.2. Méthodes de configuration par plateforme

#### 2.2.1. Windows (MSI)

- **Variables d'environnement système** : l'utilisateur peut les définir via `Paramètres système > Variables d'environnement`.
- **Script de lancement** : créer un fichier `.bat` qui définit les variables puis lance l'exécutable.
- **Fichier `.env` externe** : placer le fichier `.env` dans le répertoire d'installation (à côté de l'exe). L'application le lira automatiquement.
- **Modification du raccourci** : après installation, modifier le raccourci pour lancer un script plutôt que l'exe directement.

#### 2.2.2. macOS (DMG/PKG)

- **Fichier `.env`** : placer le fichier dans le répertoire de travail depuis lequel le binaire est lancé. Le lancement depuis Terminal est détaillé plus bas.
- **Variables d'environnement globales** : utiliser `launchctl setenv` ou un fichier `~/.zshrc`.
- **Modification du `Info.plist`** : ajouter la clé `LSEnvironment` (méthode avancée, nécessite de resigner l'application).
- Les DMG/PKG produits par le pipeline ne sont pas signés ni notariés. Pour éviter les blocages Gatekeeper lors d'une distribution publique, signer avec un certificat Apple Developer ID, faire notariser les paquets par Apple et agrafer le résultat.
- Le runtime Java inclus cible l'architecture du runner de compilation. Un paquet arm64 ne s'exécute pas nativement sur un Mac Intel.

#### 2.2.3. Linux (DEB/RPM)

- **Paquets générés actuellement** : créer un fichier `.env` dans le répertoire de travail depuis lequel le binaire est lancé. Les paquets DEB/RPM `jpackage` ne créent pas le fichier de configuration ni le service systemd.
- **Déploiement systemd personnalisé** : si vous créez vous-même un service, configurez explicitement `WorkingDirectory=` vers le dossier du `.env` ou fournissez les variables avec `EnvironmentFile=`.

---

## 3. Dépendances externes : PostgreSQL et Redis

L'application **exige** un serveur PostgreSQL et un serveur Redis accessibles.  
Les installateurs ne les incluent pas et ne les installent pas automatiquement.

### 3.1. PostgreSQL

- L'utilisateur doit avoir un serveur PostgreSQL (local ou distant).
- La base de données et l'utilisateur doivent être créés au préalable.
- Les informations de connexion doivent être fournies via les variables d'environnement.

### 3.2. Redis

- Un serveur Redis doit être disponible.
- Si Redis est protégé par mot de passe, renseigner `REDIS_PASSWORD`.

**Pour une distribution simplifiée**, vous pouvez envisager d'embarquer ces services (par exemple via Docker) ou d'offrir une option d'installation groupée, mais cela sort du cadre des installateurs natifs.

---

## 4. Configuration spécifique dans les paquets

### 4.1. Windows (MSI)

- Le raccourci créé par `jpackage --win-shortcut` lancera directement l'exécutable sans variables définies.  
  **Solution recommandée** : lors de la génération, ne pas créer de raccourci, puis fournir un script `.bat` d'installation qui configure les variables et crée le raccourci approprié.  
  Ou bien modifier le raccourci après installation.

### 4.2. macOS (DMG/PKG)

- L'application est un bundle `.app`. Les variables peuvent être définies via un fichier `.env` placé dans le bundle ou dans le dossier utilisateur.  
- Si vous générez un PKG, pensez à inclure un script `postinstall` qui crée le fichier de configuration avec des valeurs par défaut.

### 4.3. Linux (DEB/RPM)

- Les paquets actuels n'incluent pas de scripts `postinst`/RPM spécifiques et ne créent pas d'utilisateur système ni de service systemd.
- Pour une installation comme service, créez et configurez séparément un utilisateur, un fichier `.env` protégé et une unité systemd avec un `WorkingDirectory` correspondant au dossier du `.env`.

---

## 5. Guide d'installation par plateforme

Cette section fournit des instructions détaillées et des scripts pour chaque système d'exploitation.

### 5.1. Windows (MSI)

#### Signature de l'installateur
Un MSI généré sans certificat de signature de code est non signé. Windows peut donc afficher un avertissement indiquant qu'il ne peut pas authentifier l'éditeur, et une stratégie de sécurité peut empêcher son exécution. Le registre GitLab et le téléchargement HTTPS ne signent pas le MSI.

Pour produire un MSI dont l'éditeur est authentifié, configurez les secrets GitHub Actions `WINDOWS_SIGNING_CERTIFICATE_BASE64` (fichier PFX encodé en Base64) et `WINDOWS_SIGNING_CERTIFICATE_PASSWORD` (mot de passe du PFX). Le certificat doit être valide, contenir sa clé privée et être approuvé par les ordinateurs cibles. Sans ces secrets, le pipeline publie un MSI non signé et émet un avertissement dans ses logs. Un certificat auto-signé n'est pas approuvé par défaut par les autres ordinateurs.

#### Démarrage de l'application
Le MSI installe l'application Spring Boot avec le frontend Vue embarqué ; ce n'est pas une fenêtre graphique autonome. Le raccourci démarre le serveur et une fenêtre console reste visible pour afficher les logs et les erreurs. Après démarrage, ouvrez dans un navigateur `http://localhost:<SERVER_PORT>` (8099 si le port par défaut est conservé). Configurez d'abord le fichier `.env` et assurez-vous que PostgreSQL et Redis sont accessibles ; sans cette configuration, l'application peut s'arrêter au démarrage. Consultez les logs de la console pour identifier l'erreur.

#### Prérequis
- Windows 10 ou 11 (64 bits).
- PostgreSQL installé (localement ou accessible à distance).
- Redis installé (localement ou accessible à distance).

#### Installation
1. Double-cliquez sur le fichier `sfe-backend-windows.msi`.
2. Suivez l'assistant d'installation (acceptez les valeurs par défaut ou personnalisez le dossier).
3. Une fois installé, l'application se trouve par défaut dans `C:\Program Files\sfe-backend-windows\`.

#### Configuration
Vous avez trois options pour définir les variables d'environnement :

##### Option A : Fichier `.env` dans le répertoire d'installation
Créez un fichier nommé `.env` dans le dossier d'installation (ex. `C:\Program Files\sfe-backend-windows\.env`) avec le contenu suivant :

```ini
SERVER_PORT=8099
DB_URL=jdbc:postgresql://localhost:5432/afriklonnya_sfe_db
DB_USERNAME=afriklonnya_sfe_user
DB_PASSWORD=********
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
REDIS_TIMEOUT=2000ms
```

L'application le chargera automatiquement au démarrage.

##### Option B : Variables d'environnement système
- Ouvrez le menu Démarrer, recherchez "Variables d'environnement" et sélectionnez "Modifier les variables d'environnement système".
- Cliquez sur "Variables d'environnement...".
- Sous "Variables système" ou "Variables utilisateur", ajoutez chaque variable (Nom et Valeur).

##### Option C : Script de lancement personnalisé
Créez un fichier `start-sfe.bat` n'importe où avec le contenu :

```batch
@echo off
set SERVER_PORT=8099
set DB_URL=jdbc:postgresql://localhost:5432/afriklonnya_sfe_db
set DB_USERNAME=afriklonnya_sfe_user
set DB_PASSWORD=********
set REDIS_HOST=localhost
set REDIS_PORT=6379
set REDIS_PASSWORD=
set REDIS_TIMEOUT=2000ms

"C:\Program Files\sfe-backend-windows\sfe-backend-windows.exe"
```

Puis créez un raccourci vers ce script et utilisez-le pour lancer l'application.

#### Vérification
- Ouvrez un navigateur et allez sur `http://localhost:8099/actuator/health`. Vous devriez voir `{"status":"UP"}`.

---

### 5.2. macOS (DMG/PKG)

#### Prérequis
- macOS 11 (Big Sur) ou plus récent.
- PostgreSQL installé (via Homebrew ou autre).
- Redis installé (via Homebrew ou autre).

#### Installation
- **DMG** : double-cliquez sur le fichier `.dmg`, puis glissez l'application `sfe-backend-macos.app` dans le dossier `Applications`.
- **PKG** : double-cliquez sur le fichier `.pkg` et suivez l'assistant.

#### Configuration

##### Option A : Fichier `.env` dans le dossier de configuration
Créez un dossier de configuration, puis un fichier `.env` dans ce dossier. Lancez ensuite le binaire depuis ce dossier dans Terminal afin que l'application trouve le fichier :

```ini
SERVER_PORT=8099
DB_URL=jdbc:postgresql://localhost:5432/afriklonnya_sfe_db
DB_USERNAME=afriklonnya_sfe_user
DB_PASSWORD=********
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
REDIS_TIMEOUT=2000ms
```

##### Option B : Variables d'environnement globales (session utilisateur)
Ajoutez les lignes suivantes à `~/.zshrc` (ou `~/.bash_profile` selon votre shell) :

```bash
export SERVER_PORT=8099
export DB_URL="jdbc:postgresql://localhost:5432/afriklonnya_sfe_db"
export DB_USERNAME="afriklonnya_sfe_user"
export DB_PASSWORD="********"
export REDIS_HOST="localhost"
export REDIS_PORT="6379"
export REDIS_PASSWORD=""
export REDIS_TIMEOUT="2000ms"
```

Puis rechargez avec `source ~/.zshrc`.

##### Option C : Utilisation de `launchctl` (persistant)
```bash
launchctl setenv SERVER_PORT 8099
launchctl setenv DB_URL "jdbc:postgresql://localhost:5432/afriklonnya_sfe_db"
# ... répétez pour chaque variable
```

#### Lancement
Le DMG/PKG contient le serveur Spring Boot et le frontend Vue embarqué, pas une fenêtre graphique autonome. Après démarrage, ouvrez l'interface dans un navigateur à `http://localhost:<SERVER_PORT>` (8099 si le port par défaut est conservé). Pour voir les logs, placez-vous dans le dossier contenant le `.env` et lancez le binaire depuis Terminal :

```bash
cd /chemin/vers/le/dossier-de-configuration
"/Applications/sfe-backend-macos.app/Contents/MacOS/sfe-backend-macos"
```

Les installations actuelles ne créent pas de service `launchd`; un lancement depuis le Finder ne fournit pas de fenêtre de logs.

#### Vérification
Ouvrez un navigateur et accédez à `http://localhost:8099/actuator/health`.

---

### 5.3. Linux (DEB/RPM)

#### Prérequis
- Distribution basée sur Debian (Ubuntu, Debian) pour le `.deb`, ou basée sur RHEL (CentOS, Fedora, RHEL) pour le `.rpm`.
- PostgreSQL et Redis installés.

#### Installation

##### Debian/Ubuntu (`.deb`)
```bash
sudo dpkg -i sfe-backend.deb
sudo apt-get install -f   # pour résoudre d'éventuelles dépendances manquantes
```

##### RHEL/CentOS (`.rpm`)
```bash
sudo rpm -ivh sfe-backend.rpm
```

#### Configuration
`jpackage` installe l'application et son runtime Java (généralement sous `/opt/sfe-backend`), mais les paquets actuels ne créent pas d'utilisateur système, de fichier `/etc/sfe-backend/sfe-backend.conf` ni de service systemd. Créez le fichier `.env` dans un dossier de configuration :

```bash
nano .env
```

Ajoutez :

```ini
SERVER_PORT=8099
DB_URL=jdbc:postgresql://localhost:5432/afriklonnya_sfe_db
DB_USERNAME=afriklonnya_sfe_user
DB_PASSWORD=********
REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
REDIS_TIMEOUT=2000ms
```

#### Lancement et vérification
Depuis le dossier contenant le `.env`, lancez l'application installée :

```bash
cd /chemin/vers/le/dossier-de-configuration
/opt/sfe-backend/bin/sfe-backend
```

La console affiche les erreurs de démarrage. Lorsque le serveur démarre correctement, vérifiez :

```bash
curl http://localhost:8099/actuator/health
```

Les paquets DEB/RPM ne sont pas signés cryptographiquement par ce pipeline. Le SHA-256 publié avec chaque fichier détecte une altération accidentelle, mais ne remplace pas une signature d'éditeur.

---

## 6. Test sur des machines propres

Avant de distribuer les installateurs, effectuez des tests sur des machines virtuelles ou des environnements sans outils de développement.

### 6.1. Vérifications après installation

- L'installation se termine sans erreur.
- L'application démarre (via le raccourci, le service ou la commande).
- Les logs indiquent une connexion réussie à PostgreSQL et Redis.
- Le healthcheck Actuator répond : `http://<host>:<port>/actuator/health` → `{"status":"UP"}`.
- Les clés JWT et de licence sont chargées correctement (pas d'erreur au démarrage).

### 6.2. Scénarios à tester

- **Installation standard** : avec PostgreSQL et Redis locaux.
- **Connexion à un serveur distant** : PostgreSQL et Redis sur une autre machine.
- **Mise à jour** : installation d'une nouvelle version par-dessus l'ancienne (les données de configuration doivent être préservées).
- **Désinstallation** : vérifier que tout est supprimé proprement.

---

## 7. Mise en réseau et déploiement sur un serveur

Cette section explique comment rendre l'application accessible depuis d'autres machines du réseau ou depuis Internet.

### 7.1. Configuration de l’application pour un accès réseau

Par défaut, le fichier `application.properties` contient déjà `server.address=0.0.0.0`, ce qui signifie que l'application écoute sur toutes les interfaces réseau. Elle est donc prête à accepter des connexions distantes.

Vérifiez que cette propriété n'est pas écrasée par une variable d'environnement ou un fichier de configuration. Si besoin, vous pouvez la forcer en ajoutant dans le fichier `.env` ou dans la configuration système :

```
SERVER_ADDRESS=0.0.0.0
```

### 7.2. Ouverture des ports du pare-feu

Le port utilisé (par défaut 8099) doit être ouvert dans le pare-feu de la machine hôte.

#### Windows (Pare-feu Windows)

Ouvrez PowerShell **en tant qu'administrateur** et exécutez :

```powershell
New-NetFirewallRule -DisplayName "SFE Backend" -Direction Inbound -Protocol TCP -LocalPort 8099 -Action Allow
```

#### Linux (iptables / firewalld / ufw)

Selon le système de pare-feu utilisé :

- **UFW (Ubuntu/Debian)** :
  ```bash
  sudo ufw allow 8099/tcp
  ```

- **Firewalld (RHEL/CentOS)** :
  ```bash
  sudo firewall-cmd --permanent --add-port=8099/tcp
  sudo firewall-cmd --reload
  ```

- **iptables** :
  ```bash
  sudo iptables -A INPUT -p tcp --dport 8099 -j ACCEPT
  sudo iptables-save > /etc/iptables/rules.v4   # selon la distribution
  ```

#### macOS (Pare-feu applicatif)

macOS utilise un pare-feu applicatif. Autorisez les connexions entrantes pour `sfe-backend-macos` dans `Préférences Système > Sécurité et confidentialité > Pare-feu`.

### 7.3. Accès distant à PostgreSQL et Redis

Si PostgreSQL et/ou Redis sont sur une autre machine que celle qui exécute l'application, il faut configurer ces services pour accepter les connexions distantes.

#### PostgreSQL

1. Modifiez `postgresql.conf` (souvent dans `/etc/postgresql/<version>/main/` ou `/var/lib/pgsql/data/`) :
   ```
   listen_addresses = '*'   # ou l'adresse IP spécifique
   ```

2. Modifiez `pg_hba.conf` pour autoriser la connexion depuis l'adresse de l'application :
   ```
   host    afriklonnya_sfe_db    afriklonnya_sfe_user    <IP_de_l_app>/32    md5
   ```

3. Redémarrez PostgreSQL :
   ```bash
   sudo systemctl restart postgresql   # ou selon la distribution
   ```

4. Assurez-vous que le port 5432 est ouvert sur le pare-feu du serveur PostgreSQL.

#### Redis

Par défaut, Redis n'écoute que sur `127.0.0.1`. Pour autoriser les connexions distantes :

1. Modifiez `redis.conf` (souvent `/etc/redis/redis.conf`) :
   ```
   bind 0.0.0.0   # ou l'adresse IP spécifique
   protected-mode no   # seulement si vous utilisez un mot de passe ou un pare-feu
   requirepass votre_mot_de_passe   # fortement recommandé
   ```

2. Redémarrez Redis :
   ```bash
   sudo systemctl restart redis
   ```

3. Ouvrez le port 6379 sur le pare-feu (si nécessaire).

4. Mettez à jour la variable `REDIS_HOST` dans la configuration de l'application avec l'adresse IP du serveur Redis.

### 7.4. Utilisation d’un proxy inverse (optionnel mais recommandé)

Pour exposer l'application proprement (port 80/443, nom de domaine, terminaison SSL), installez un proxy inverse comme **nginx** ou **Apache**.

#### Exemple avec nginx

Installez nginx :

```bash
sudo apt update
sudo apt install nginx
```

Créez un fichier de configuration `/etc/nginx/sites-available/sfe-backend` :

```nginx
server {
    listen 80;
    server_name sfe.example.com;

    location / {
        proxy_pass http://127.0.0.1:8099;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

Activez le site :

```bash
sudo ln -s /etc/nginx/sites-available/sfe-backend /etc/nginx/sites-enabled/
sudo nginx -t
sudo systemctl reload nginx
```

Désormais, l'application est accessible via `http://sfe.example.com`.

### 7.5. Sécurisation avec HTTPS

Pour la production, il est fortement recommandé d'utiliser HTTPS. Vous pouvez obtenir un certificat gratuit avec Let's Encrypt.

#### Avec Certbot et nginx

```bash
sudo apt install certbot python3-certbot-nginx
sudo certbot --nginx -d sfe.example.com
```

Certbot modifiera automatiquement la configuration nginx pour activer HTTPS et rediriger le trafic HTTP vers HTTPS.

#### Vérification finale

- Depuis une autre machine du réseau, testez l'accès :
  ```
  curl http://<adresse_ip_du_serveur>:8099/actuator/health
  ```
  ou
  ```
  curl https://sfe.example.com/actuator/health
  ```

- Si tout fonctionne, vous devriez recevoir `{"status":"UP"}`.

---

## 8. Gestion des versions et mises à jour

Actuellement, la version est codée en dur (`APP_VERSION: "1.0.0"` dans GitHub Actions et dans le pipeline GitLab).  
Pour faciliter les mises à jour, utilisez une variable d'environnement ou un tag Git :

- Dans GitHub Actions : `APP_VERSION: ${{ github.ref_name }}` (si les tags sont utilisés).
- Dans GitLab CI : `$CI_COMMIT_TAG` ou `$CI_COMMIT_SHORT_SHA`.

Assurez-vous que la version est cohérente entre les installateurs et le numéro de version affiché par l'application.

---

## 9. Documentation utilisateur

Fournissez un guide d'installation clair, incluant :

- **Prérequis** : PostgreSQL, Redis (avec versions minimales).
- **Comment définir les variables d'environnement** selon l'OS.
- **Où placer le fichier `.env`** (s'il est utilisé).
- **Comment vérifier le bon fonctionnement** (URL du healthcheck, Swagger).
- **Procédure de désinstallation**.
- **Comment configurer un accès réseau** (voir section 7).

---

## 10. Conclusion

Pour que les installateurs natifs fonctionnent correctement, il est essentiel de :

1. **Garantir que le JAR contient toutes les ressources nécessaires** (clés JWT, licence).
2. **Assurer que le JAR est exécutable** (plugin Spring Boot).
3. **Fournir un mécanisme de configuration des variables d'environnement** adapté à chaque plateforme.
4. **Documenter les dépendances externes** (PostgreSQL, Redis) et les étapes d'installation.
5. **Tester sur des machines propres** avant distribution.
6. **Configurer correctement le réseau** pour permettre l'accès distant si nécessaire.

En suivant ces recommandations, vous offrirez une expérience d'installation fiable et professionnelle à vos utilisateurs.
