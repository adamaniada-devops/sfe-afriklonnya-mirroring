
```markdown
# API Authentification - v1

## Base URL
`/v1/auth`

## Endpoints

### `POST /register` – Inscription

**Body (JSON)**

| Champ      | Type   | Obligatoire | Contrainte                     |
|------------|--------|-------------|--------------------------------|
| username   | string | non*        | unique                         |
| email      | string | non*        | unique, format email           |
| phone      | string | non*        | unique                         |
| password   | string | oui         | min 8 caractères (exemple)     |

\* Au moins un des trois (`username`, `email`, `phone`) doit être fourni.

**Exemple requête**
```json
{
  "username": "john_doe",
  "email": "john@example.com",
  "phone": "+2250701020304",
  "password": "Secret123!"
}
```

**Réponse (201 Created)**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIs...",
  "userId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "username": "john_doe",
  "email": "john@example.com",
  "phone": "+2250701020304",
  "profileId": "123e4567-e89b-12d3-a456-426614174000"
}
```

**Codes d’erreur**
- `400` – Validation échouée (champ manquant ou invalide)
- `409` – Identifiant déjà existant
- `500` – Profil par défaut `ROLE_USER` absent en base

---

### `POST /login` – Connexion

**Body**
```json
{
  "identifier": "john@example.com",   // username, email ou phone
  "password": "Secret123!"
}
```

**Réponse (200 OK)** – identique à `/register`

**Erreurs**
- `401` – Identifiant ou mot de passe incorrect
- `401` – Compte désactivé
- `400` – Paramètre manquant

---

### `POST /refresh` – Rafraîchir le token

**Body**
```json
{
  "refreshToken": "eyJhbGciOiJIUzI1NiIs..."
}
```

**Réponse (200 OK)** – nouveau token (même structure)

**Erreurs**
- `400` – Token invalide ou mal formé
- `401` – Token révoqué
- `401` – Compte désactivé
- `404` – Utilisateur non trouvé

---

### `POST /logout` – Déconnexion

**Header**
```
Authorization: Bearer <token>
```

**Réponse (204 No Content)**

**Erreurs**
- `401` – Token manquant ou invalide

---

## Structure des erreurs (standard)

```json
{
  "timestamp": "2025-02-10T10:15:30",
  "status": 400,
  "error": "Paramètre invalide",
  "message": "L'identifiant ne peut être vide",
  "path": "/v1/auth/login"
}
```

**Erreur de validation détaillée**
```json
{
  "timestamp": "2025-02-10T10:15:30",
  "status": 400,
  "error": "Erreur de validation",
  "message": "Les données fournies sont invalides",
  "path": "/v1/auth/register",
  "fieldErrors": {
    "email": "l'email doit être valide",
    "password": "mot de passe trop court"
  }
}
```

---

## Règles métier

- Un utilisateur est créé avec le profil `ROLE_USER` (doit exister en base).
- Les mots de passe sont hashés avec BCrypt.
- Le token JWT est signé et peut être révoqué (logout / refresh).
- Un compte désactivé (`active = false`) ne peut pas se connecter ni rafraîchir.

---

## Exemples cURL

### Inscription
```bash
curl -X POST http://localhost:8080/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username":"alice","email":"alice@ex.com","phone":"+33612345678","password":"Azerty123!"}'
```

### Connexion
```bash
curl -X POST http://localhost:8080/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"identifier":"alice@ex.com","password":"Azerty123!"}'
```

### Rafraîchissement
```bash
curl -X POST http://localhost:8080/v1/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<votre_token>"}'
```

### Déconnexion
```bash
curl -X POST http://localhost:8080/v1/auth/logout \
  -H "Authorization: Bearer <votre_token>"
```

---

**Version API :** 1.0  
**Documentation Swagger :** `/swagger-ui/index.html` (tag `Authentification`)
```
