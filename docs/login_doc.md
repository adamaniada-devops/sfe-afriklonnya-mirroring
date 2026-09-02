# Connexion utilisateur

## Endpoint

`POST /v1/auth/login`

## Description

Authentifie un utilisateur à partir d’un identifiant (username, email ou numéro de téléphone) et de son mot de passe.  
En cas de succès, un token JWT est retourné et doit être utilisé dans l’en-tête `Authorization` pour les requêtes protégées.

---

## Requête

### Headers

| Clé          | Valeur               |
|--------------|----------------------|
| Content-Type | `application/json`   |

### Body (JSON)

| Champ        | Type   | Obligatoire | Description                                    |
|--------------|--------|-------------|------------------------------------------------|
| `identifier` | string | oui         | username **ou** email **ou** phone de l’utilisateur |
| `password`   | string | oui         | mot de passe en clair                          |

#### Exemple

```json
{
  "identifier": "john.doe@example.com",
  "password": "Secret123!"
}
```

---

## Réponse

### Succès (200 OK)

```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "userId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "username": "john_doe",
  "email": "john.doe@example.com",
  "phone": "+2250701020304",
  "profileId": "123e4567-e89b-12d3-a456-426614174000"
}
```

| Champ       | Type     | Description                          |
|-------------|----------|--------------------------------------|
| `token`     | string   | JWT à utiliser pour les requêtes     |
| `userId`    | UUID     | Identifiant interne de l’utilisateur |
| `username`  | string   | Nom d’utilisateur                    |
| `email`     | string   | Email (peut être null)               |
| `phone`     | string   | Téléphone (peut être null)           |
| `profileId` | UUID     | Identifiant du profil (rôle) associé |

### Erreurs

| Statut | Corps d’erreur (exemple)                                                                 | Cause fréquente                          |
|--------|------------------------------------------------------------------------------------------|------------------------------------------|
| 400    | `{"error":"Paramètre manquant","message":"..."}`                                         | `identifier` ou `password` absent        |
| 401    | `{"error":"Échec d'authentification","message":"Identifiant ou mot de passe incorrect"}` | Mauvais couple identifiant / mot de passe|
| 401    | `{"error":"Compte désactivé","message":"..."}`                                           | `active = false` – contacter l’admin     |
| 500    | `{"error":"Erreur interne du serveur","message":"..."}`                                  | Problème technique (base de données, etc.)|

#### Exemple d’erreur (401)

```json
{
  "timestamp": "2025-02-10T10:15:30",
  "status": 401,
  "error": "Échec d'authentification",
  "message": "Identifiant ou mot de passe incorrect",
  "path": "/v1/auth/login"
}
```

---

## Utilisation du token après login

Ajouter l’en-tête suivant à chaque requête nécessitant une authentification :

```
Authorization: Bearer <token>
```

---

## Exemple avec cURL

```bash
curl -X POST http://localhost:8080/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "identifier": "john.doe@example.com",
    "password": "Secret123!"
  }'
```
