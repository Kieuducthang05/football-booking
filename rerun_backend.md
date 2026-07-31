cd C:\project\football-booking\backend

docker compose config --quiet
docker compose build --no-cache backend
docker compose up -d --force-recreate backend
docker compose up -d postgres