# StreamHost

Full-stack media hosting and HLS video streaming service built with Spring Boot 4 (Java 25), PostgreSQL, FFmpeg, and Next.js 16.

## Requirements

- Java 25
- PostgreSQL 17+ (`streaming_service` database)
- `ffmpeg` and `ffprobe` on `PATH`
- Node.js 20+

## Environment Variables

Backend defaults are configured in `src/main/resources/application.properties`:

- `JWT_SECRET` (required)
- `DB_USERNAME` (default: `Ashwin`)
- `DB_PASSWORD` (default: empty)
- `STORAGE_TYPE` (`local` by default, or `s3`)
- `STORAGE_LOCAL_DIR` (default: `./storage`)
- `AWS_S3_BUCKET`, `AWS_S3_REGION` (used when `STORAGE_TYPE=s3`)

Frontend API base URL lives in `frontend/.env.local` (`NEXT_PUBLIC_API_URL=http://localhost:8080`).

## Running Locally

Start both backend (`:8080`) and frontend (`:3000`):

```zsh
./start-fullstack.sh
```

Or run them separately:

```zsh
./mvnw spring-boot:run
cd frontend && npm run dev
```

## Checks

```zsh
./mvnw test
cd frontend && npm run lint && npm run build
```
