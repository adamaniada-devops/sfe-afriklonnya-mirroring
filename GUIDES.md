# GUIDES

scp target/afriklonnya-sfe-backend-1.0.0.jar vps146-af-devops:/var/www/sfe/
ssh vps146-af-devops "ls -lh /var/www/sfe/afriklonnya-sfe-backend-1.0.0.jar"

docker compose -f docker-compose.production.yml ps

docker compose -f docker-compose.production.yml down -v && docker compose -f docker-compose.production.yml up -d



cd /var/www/sfe

# 1. Vérifier le Dockerfile
cat Dockerfile.production

# 2. Vérifier les dates
ls -la afriklonnya-sfe-backend-1.0.0.jar
docker images afriklonnya-sfe-backend-app-sfe-backend

# 3. Forcer la reconstruction SANS cache
docker compose -f docker-compose.production.yml down -v
docker compose -f docker-compose.production.yml build --no-cache app-sfe-backend
docker compose -f docker-compose.production.yml up -d

# 4. Vérifier que le nouveau jar est bien dans l'image
docker exec app-sfe-backend ls -la /app/app.jar
# La date doit correspondre à 19:18

# 5. Logs
docker logs -f app-sfe-backend


taskkill /F /IM java.exe
