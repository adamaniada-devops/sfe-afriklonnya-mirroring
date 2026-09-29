# MANUEL DEPLOY

## Local
```bash
ssh vps146-af-devops "ls -lh /var/www/sfe/afriklonnya-sfe-backend-1.0.0.jar"
scp target/afriklonnya-sfe-backend-1.0.0.jar vps146-af-devops:/var/www/sfe/
ssh vps146-af-devops "ls -lh /var/www/sfe/afriklonnya-sfe-backend-1.0.0.jar"
```

## VPS
```bash
ssh vps146-af-devops

cd /var/www/sfe

# Vérifs
cat Dockerfile.production
ls -la afriklonnya-sfe-backend-1.0.0.jar
docker images afriklonnya-sfe-backend-app-sfe-backend

# Rebuild sans cache
docker compose -f docker-compose.production.yml down -v
docker compose -f docker-compose.production.yml build --no-cache app-sfe-backend
docker compose -f docker-compose.production.yml up -d

# Vérif jar dans l'image (date = 19:18)
docker exec app-sfe-backend ls -la /app/app.jar

# Logs
docker logs -f app-sfe-backend
```

> ⚠️ `down -v` supprime les volumes (données DB possibles).
