# Génération d'artefacts natifs avec jpackage

## Prérequis
- Avoir JDK 21+ installé et `jpackage` accessible (ou utiliser le chemin complet).
- Avoir construit le fat JAR : `mvn clean install`
- Le JAR produit : `target/afriklonnya-sfe-backend-1.0.0.jar`

---

## Windows

### 1. Installateur MSI (nécessite WiX Toolset 3.x)
```cmd
jpackage --type msi --name SFE-Backend --input target --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --dest dist --win-menu --win-shortcut
```

### 2. Dossier autonome (app-image)
```cmd
jpackage --type app-image --name SFE-Backend --input target --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --dest dist
```

---

## Linux

### 1. Dossier autonome (app-image)
```bash
jpackage --type app-image --name SFE-Backend --input target --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --dest dist
```

### 2. Paquet DEB (Debian, Ubuntu, Mint…)
```bash
jpackage --type deb --name sfe-backend --input target --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --dest dist
```
**Prérequis :** `sudo apt install fakeroot dpkg`

### 3. Paquet RPM (Fedora, RHEL, CentOS…)
```bash
jpackage --type rpm --name sfe-backend --input target --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --dest dist
```
**Prérequis :** `sudo dnf install rpm-build`

---

## macOS

### 1. Dossier autonome (app-image)
```bash
jpackage --type app-image --name SFE-Backend --input target --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --dest dist
```

### 2. Image DMG (distribution classique)
```bash
jpackage --type dmg --name SFE-Backend --input target --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --dest dist
```

### 3. Paquet PKG (installateur)
```bash
jpackage --type pkg --name SFE-Backend --input target --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --dest dist
```

---

## Remarques importantes
- Chaque commande doit être exécutée **sur l’OS cible** (pas de cross-compilation).
- Le fat JAR Spring Boot doit être lancé par `org.springframework.boot.loader.JarLauncher` ; conservez `--main-class` dans chaque commande `jpackage`.
- Le nom du paquet Linux doit être en **minuscules** (`sfe-backend`).
- Sur Windows, si `jpackage` n’est pas dans le `PATH`, utilisez le chemin complet comme indiqué.
- Sur Linux/macOS, `jpackage` est généralement accessible si le JDK est dans le `PATH`.
- Pour Windows MSI, **WiX Toolset 3.x** doit être installé et son dossier `bin` ajouté au `PATH`.
- Tous les artefacts générés embarquent un JRE, donc aucune installation Java n’est requise sur la machine cible.
- Le runtime macOS dépend de l’architecture du runner. Les DMG/PKG publiés actuellement ne sont pas signés ni notariés ; Gatekeeper peut en bloquer l’ouverture.
- Les paquets DEB/RPM installent l’application et son runtime, mais ne créent ni raccourci de bureau, ni fichier `.env`, ni service systemd.
