# MinIO File Storage Service

A small Spring Boot service that stores uploaded files in [MinIO](https://min.io)
(S3-compatible object storage) and keeps their metadata in an embedded H2
database. Showcases a clean **Controller → Service → Repository** layering with
two repositories — one JPA, one MinIO — and ships with a Jenkins pipeline that
builds and deploys the app as a Docker container.

> Java **21** (LTS) &nbsp;·&nbsp; Spring Boot **4.0.6** &nbsp;·&nbsp; MinIO SDK **8.5.17** &nbsp;·&nbsp; springdoc-openapi **3.0.3**

---

## Table of Contents

1. [Architecture](#architecture)
2. [API](#api)
3. [Quick start (local, Docker Compose)](#quick-start-local-docker-compose)
4. [Run without Docker](#run-without-docker)
5. [Install MinIO from scratch](#install-minio-from-scratch)
   - [Local: Docker (fastest)](#local-docker-fastest)
   - [Local: Windows binary](#local-windows-binary)
   - [Local: macOS / Linux binary](#local-macos--linux-binary)
   - [Production: Linux server with systemd](#production-linux-server-with-systemd)
   - [Create the bucket & access key](#create-the-bucket--access-key)
6. [Configuration](#configuration)
7. [Jenkins CI/CD](#jenkins-cicd)
8. [Production checklist](#production-checklist)
9. [Project layout](#project-layout)

---

## Architecture

```
HTTP ──▶ FileController ──▶ FileService ──┬──▶ FileMetadataRepository  (JPA → H2)
                                          └──▶ MinioStorageRepository  (MinIO SDK)
```

- **Controller** — REST surface, no business logic.
- **Service** — coordinates the two repositories inside a transaction. Generates
  the UUID that doubles as both the database primary key and the MinIO object key.
- **MinioStorageRepository** — thin wrapper around `MinioClient`; the only place
  in the codebase that knows about MinIO argument builders.
- **FileMetadataRepository** — standard Spring Data JPA repository.

Why two repositories? In real systems the *bytes* live in object storage and the
*metadata* lives in a relational database. Keeping them in separate repositories
makes that boundary explicit and lets you swap MinIO for AWS S3, GCS, or Azure
Blob without touching the service layer.

## API

| Method | Path | Description |
|--------|------|-------------|
| `POST`   | `/api/files`              | Multipart upload, returns JSON metadata |
| `GET`    | `/api/files`              | List all stored files |
| `GET`    | `/api/files/{id}`         | Download file by UUID |
| `GET`    | `/api/files/{id}/metadata`| Metadata only |
| `DELETE` | `/api/files/{id}`         | Remove file + metadata |

Interactive docs: **http://localhost:8080/swagger-ui.html**

H2 console (dev only): **http://localhost:8080/h2-console**
(JDBC URL `jdbc:h2:file:./data/filedb`, user `sa`, no password)

## Quick start (local, Docker Compose)

Spins up MinIO + the app together:

```bash
docker compose up --build
```

- App: <http://localhost:8080/swagger-ui.html>
- MinIO console: <http://localhost:9001>  (login `minioadmin` / `minioadmin`)

Upload a file:

```bash
curl -F "file=@README.md" http://localhost:8080/api/files
```

Response:

```json
{
  "id": "9b3c...",
  "objectKey": "9b3c...",
  "originalFilename": "README.md",
  "contentType": "text/markdown",
  "size": 1234,
  "uploadedAt": "2026-05-21T16:00:00Z"
}
```

Download:

```bash
curl -o out.md http://localhost:8080/api/files/9b3c...
```

## Run without Docker

You need a MinIO instance reachable from your machine first — see the next
section. Then:

```bash
# Make sure MINIO_* env vars point at a running MinIO server
export MINIO_ENDPOINT=http://localhost:9000
export MINIO_ACCESS_KEY=minioadmin
export MINIO_SECRET_KEY=minioadmin
export MINIO_BUCKET=files

mvn spring-boot:run
```

## Install MinIO from scratch

MinIO is a single static binary. Pick the path that matches your environment.

### Local: Docker (fastest)

```bash
docker run -d --name minio \
  -p 9000:9000 -p 9001:9001 \
  -e MINIO_ROOT_USER=minioadmin \
  -e MINIO_ROOT_PASSWORD=minioadmin \
  -v minio-data:/data \
  minio/minio server /data --console-address ":9001"
```

### Local: Windows binary

PowerShell:

```powershell
# Download
Invoke-WebRequest -Uri https://dl.min.io/server/minio/release/windows-amd64/minio.exe -OutFile minio.exe

# Pick a data dir
mkdir C:\minio-data

# Set root credentials (any other will let MinIO refuse to start in production)
$env:MINIO_ROOT_USER     = "minioadmin"
$env:MINIO_ROOT_PASSWORD = "minioadmin"

# Run
.\minio.exe server C:\minio-data --console-address ":9001"
```

- S3 API:   <http://localhost:9000>
- Console:  <http://localhost:9001>

### Local: macOS / Linux binary

```bash
# macOS (Homebrew)
brew install minio/stable/minio

# Linux (x86_64)
wget https://dl.min.io/server/minio/release/linux-amd64/minio
chmod +x minio
sudo mv minio /usr/local/bin/

mkdir -p ~/minio-data
MINIO_ROOT_USER=minioadmin MINIO_ROOT_PASSWORD=minioadmin \
  minio server ~/minio-data --console-address ":9001"
```

### Production: Linux server with systemd

Run MinIO as an unprivileged service that restarts automatically.

```bash
# 1. Install the binary
wget https://dl.min.io/server/minio/release/linux-amd64/minio
sudo chmod +x minio
sudo mv minio /usr/local/bin/

# 2. Create dedicated user + data directory
sudo useradd --system --no-create-home --shell /sbin/nologin minio-user
sudo mkdir -p /var/lib/minio /etc/minio
sudo chown -R minio-user:minio-user /var/lib/minio /etc/minio
```

Create `/etc/default/minio` (environment file consumed by the unit):

```ini
MINIO_ROOT_USER=changeme-admin
MINIO_ROOT_PASSWORD=changeme-supersecret-min-8-chars
MINIO_VOLUMES="/var/lib/minio"
MINIO_OPTS="--console-address :9001"
```

Create `/etc/systemd/system/minio.service`:

```ini
[Unit]
Description=MinIO Object Storage
Documentation=https://min.io/docs
After=network-online.target
Wants=network-online.target

[Service]
User=minio-user
Group=minio-user
EnvironmentFile=/etc/default/minio
ExecStart=/usr/local/bin/minio server $MINIO_OPTS $MINIO_VOLUMES
Restart=always
LimitNOFILE=65536

[Install]
WantedBy=multi-user.target
```

Enable it:

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now minio
sudo systemctl status minio
```

Open firewall ports `9000` (S3 API) and `9001` (console) as needed — and put
MinIO behind nginx/caddy with TLS before exposing it publicly.

### Create the bucket & access key

The application creates its bucket automatically on startup, so you only need to
do this manually if you want a dedicated, least-privileged user (recommended
for production).

**Via the web console** (`http://<minio-host>:9001`):

1. Sign in with the root user.
2. *Buckets* → *Create Bucket* → name `files`.
3. *Identity* → *Service Accounts* → *Create access key* → save the access &
   secret keys somewhere safe.
4. *Identity* → *Policies* → attach a policy limited to `arn:aws:s3:::files/*`
   to that service account.

**Via the `mc` CLI:**

```bash
mc alias set local http://localhost:9000 minioadmin minioadmin
mc mb local/files
mc admin user add local app-user app-secret-password
mc admin policy attach local readwrite --user app-user
```

Then point the app at the new credentials by setting `MINIO_ACCESS_KEY` /
`MINIO_SECRET_KEY` to `app-user` / `app-secret-password`.

## Configuration

All settings can be overridden with environment variables:

| Variable             | Default                  | Description                |
|----------------------|--------------------------|----------------------------|
| `MINIO_ENDPOINT`     | `http://localhost:9000`  | S3 API URL of MinIO        |
| `MINIO_ACCESS_KEY`   | `minioadmin`             | Access key                 |
| `MINIO_SECRET_KEY`   | `minioadmin`             | Secret key                 |
| `MINIO_BUCKET`       | `files`                  | Bucket; auto-created       |
| `SERVER_PORT`        | `8080`                   | HTTP port                  |

See `src/main/resources/application.yml` for the full list, including multipart
upload size limits (default 100 MB).

## Jenkins CI/CD

The `Jenkinsfile` defines a five-stage declarative pipeline that builds and
deploys via the same `docker-compose.yml` used for local development.

```
Checkout ─▶ Test ─▶ Package ─▶ Build & Deploy (docker compose) ─▶ Smoke Test
```

### One-time Jenkins setup

1. **Install plugins** (Manage Jenkins → Plugins):
   - *Pipeline*
   - *Git*
   - *Docker Pipeline*
   - *JUnit*
2. **Agent prerequisites** — Jenkins controller (or its agent) must have:
   - `docker` and the Compose v2 plugin (`docker compose ...`) installed, with
     the `jenkins` user in the `docker` group:
     `sudo usermod -aG docker jenkins && sudo systemctl restart jenkins`
   - `mvn` (or use the [Maven tool installer](https://plugins.jenkins.io/maven-plugin/) in *Global Tool Configuration*)
   - `curl` for the smoke test
3. **Create the pipeline job**: *New Item* → *Pipeline* →
   *Pipeline script from SCM* → point at this repository →
   *Script Path* = `Jenkinsfile`.
4. **First run** clones, tests, packages, then calls
   `docker compose build app && docker compose up -d` so MinIO and the app come
   up together. Subsequent runs reuse the same MinIO container (and its volume)
   while the app image is rebuilt and the container recreated.

### Verifying

After the pipeline finishes:

```bash
docker ps                                        # minio + minio-file-storage running
curl -F file=@README.md http://localhost:8080/api/files
```

## Production checklist

When promoting this beyond a demo:

- [ ] Replace H2 with PostgreSQL (`spring-boot-starter-data-jpa` + `postgresql` driver). Add Flyway/Liquibase migrations.
- [ ] Put MinIO behind a reverse proxy with TLS (`https://`). Update `MINIO_ENDPOINT`.
- [ ] Use a least-privilege MinIO service account, not the root user.
- [ ] Set the bucket lifecycle policy if you care about retention or versioning.
- [ ] Move credentials into Jenkins *Credentials* and inject with `withCredentials`.
- [ ] Push images to a registry (`docker push`) instead of relying on the local image cache.
- [ ] Add Spring Actuator for `/actuator/health` and wire Jenkins smoke test to it.
- [ ] Add authentication to the API endpoints (Spring Security + JWT/OAuth).

## Project layout

```
.
├── Dockerfile                  Multi-stage build (Maven → JRE 21)
├── Jenkinsfile                 Declarative CI/CD pipeline
├── docker-compose.yml          MinIO + app for local dev
├── pom.xml
├── src/main/java/com/example/filestorage/
│   ├── FileStorageApplication.java
│   ├── config/MinioConfig.java
│   ├── controller/FileController.java
│   ├── service/FileService.java
│   ├── repository/FileMetadataRepository.java   (JPA)
│   ├── repository/MinioStorageRepository.java   (MinIO)
│   ├── model/FileMetadata.java
│   └── exception/{FileNotFoundException,GlobalExceptionHandler}.java
├── src/main/resources/application.yml
└── src/test/java/com/example/filestorage/FileControllerTest.java
```
