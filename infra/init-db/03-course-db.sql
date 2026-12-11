-- Provision isolated database and user for course-service
SELECT 'CREATE USER courseuser WITH PASSWORD ''coursepass'''
WHERE NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'courseuser')\gexec

SELECT 'CREATE DATABASE coursedb OWNER courseuser'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'coursedb')\gexec

GRANT ALL PRIVILEGES ON DATABASE coursedb TO courseuser;
