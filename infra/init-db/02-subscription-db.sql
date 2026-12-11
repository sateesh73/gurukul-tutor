-- Provision isolated database and user for subscription-service
SELECT 'CREATE USER subscriptionuser WITH PASSWORD ''subscriptionpass'''
WHERE NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = 'subscriptionuser')\gexec

SELECT 'CREATE DATABASE subscriptiondb OWNER subscriptionuser'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'subscriptiondb')\gexec

GRANT ALL PRIVILEGES ON DATABASE subscriptiondb TO subscriptionuser;
