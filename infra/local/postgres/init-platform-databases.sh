#!/usr/bin/env bash
set -euo pipefail

psql \
  --username "$POSTGRES_USER" \
  --dbname "$POSTGRES_DB" \
  --set=access_password="$ACCESS_DB_PASSWORD" \
  --set=audit_password="$AUDIT_DB_PASSWORD" <<'SQL'
CREATE USER access_service WITH PASSWORD :'access_password';
CREATE DATABASE access_db OWNER access_service;

CREATE USER audit_service WITH PASSWORD :'audit_password';
CREATE DATABASE audit_db OWNER audit_service;
SQL
