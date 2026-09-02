## 1. Génération de clés OpenSSL

Cette commande permet de générer une clé privée RSA de 2048 bits, puis d'en extraire la clé publique correspondante.

```bash
# Génération de la clé privée et extraction de la clé publique
cd "/c/Users/amada/Downloads/projets/Afrik Lonnya/SFE - Afrik Lonnya/dev.backend/src/main/resources/keys"

openssl genrsa -out afriklonnya_sfe_licences_private_key.pem 2048
openssl rsa -pubout -in afriklonnya_sfe_licences_private_key.pem -out afriklonnya_sfe_public_key.pem


ssh-keygen -t ed25519 -C "adama.niada.devops@gmail.com" -f "%USERPROFILE%/.ssh/id_ed25519_gsfd_demo"
