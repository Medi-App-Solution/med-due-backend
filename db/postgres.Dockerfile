FROM postgres:18.6-alpine

COPY db/init/10-create-app-user.sql /docker-entrypoint-initdb.d/10-create-app-user.sql
