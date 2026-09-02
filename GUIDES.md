# GUIDES

- java -jar target/afriklonnya-sfe-backend-1.0.0.jar
- jpackage --type app-image --input target --name AfrikSFE --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --win-console --win-dir-chooser --win-shortcut --win-menu
- jpackage --type app-image --input target --name AfrikSFE --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher
- jpackage --type app-image --input target --name AfrikSFE --main-jar afriklonnya-sfe-backend-1.0.0.jar --main-class org.springframework.boot.loader.JarLauncher --mac-package-identifier com.afriklonnya.sfe
