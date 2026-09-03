## 1. Génération de clés OpenSSL

Cette commande permet de générer une clé privée RSA de 2048 bits, puis d'en extraire la clé publique correspondante.

```bash
# Génération de la clé privée et extraction de la clé publique
cd "/c/Users/x1/Downloads/projets/Afrik Lonnya/SFE - Afrik Lonnya/dev.backend/src/main/resources/keys"

cd "D:\Afrik Lonnya\SFE - Afrik Lonnya\dev.backend\src\main\resources\keys"

openssl genrsa -out afriklonnya_sfe_licences_private_key.pem 2048
openssl rsa -pubout -in afriklonnya_sfe_licences_private_key.pem -out afriklonnya_sfe_public_key.pem


ssh-keygen -t ed25519 -C "adama.niada.devops@gmail.com" -f "%USERPROFILE%/.ssh/id_ed25519_gsfd_demo"


bash```
mv afriklonnya_sfe_licences_private_key.pem afriklonnya_sfe_licences_private_key_backup.pem
mv afriklonnya_sfe_licences_public_key.pem afriklonnya_sfe_licences_public_key_backup.pem

# Régénérer la clé privée en PKCS#8 (à partir de zéro)
openssl ecparam -name prime256v1 -genkey -noout | openssl pkcs8 -topk8 -nocrypt -out afriklonnya_sfe_licences_private_key.pem

# Extraire la clé publique correspondante
openssl ec -in afriklonnya_sfe_licences_private_key.pem -pubout -out afriklonnya_sfe_licences_public_key.pem

head -1 afriklonnya_sfe_licences_private_key.pem
```













cd /d/Afrik\ Lonnya/SFE\ -\ Afrik\ Lonnya/dev.backend/src/main/resources/keys

# Sauvegarder les anciennes clés (P-192 ou backup)
mv afriklonnya_sfe_licences_private_key.pem afriklonnya_sfe_licences_private_key_p192_invalid.pem
mv afriklonnya_sfe_licences_public_key.pem afriklonnya_sfe_licences_public_key_p192_invalid.pem

# Générer une nouvelle paire P-256 (PKCS#8)
openssl ecparam -name prime256v1 -genkey -noout | openssl pkcs8 -topk8 -nocrypt -out afriklonnya_sfe_licences_private_key.pem
openssl ec -in afriklonnya_sfe_licences_private_key.pem -pubout -out afriklonnya_sfe_licences_public_key.pem




