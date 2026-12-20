# =====================================================================
# Gurukul Tutor - Microservices Monorepo Management Makefile
# =====================================================================
# Supports individual microservices, infrastructure, global commands,
# and composable multi-target execution.

# Auto-detect microservices with pom.xml (excluding target directories)
DETECTED_SERVICES := $(filter-out target%,$(notdir $(patsubst %/,%,$(dir $(wildcard */pom.xml)))))
SERVICES ?= $(if $(DETECTED_SERVICES),$(DETECTED_SERVICES),auth-service)

# Default target
.DEFAULT_GOAL := help

# ---------------------------------------------------------------------
# Help & Documentation
# ---------------------------------------------------------------------
help: ## Show this help message
	@echo "====================================================================="
	@echo " Gurukul Tutor - Monorepo Microservices Management"
	@echo " Detected Microservices: $(SERVICES)"
	@echo "====================================================================="
	@echo ""
	@echo "GLOBAL COMMANDS (Affects all services and/or infrastructure):"
	@awk 'BEGIN {FS = ":.*?## "} !/MAKEFILE_LIST/ && index($$2, "[GLOBAL]") {printf "  \033[36m%-25s\033[0m %s\n", $$1, substr($$2, 10)}' $(MAKEFILE_LIST) | sort
	@echo ""
	@echo "INFRASTRUCTURE COMMANDS (PostgreSQL, MongoDB, Keycloak & RabbitMQ):"
	@awk 'BEGIN {FS = ":.*?## "} !/MAKEFILE_LIST/ && index($$2, "[INFRA]") {printf "  \033[36m%-25s\033[0m %s\n", $$1, substr($$2, 9)}' $(MAKEFILE_LIST) | sort
	@echo ""
	@echo "BACKEND COMMANDS (All Java Microservices: $(SERVICES)):"
	@awk 'BEGIN {FS = ":.*?## "} !/MAKEFILE_LIST/ && index($$2, "[BACKEND]") {printf "  \033[36m%-25s\033[0m %s\n", $$1, substr($$2, 11)}' $(MAKEFILE_LIST) | sort
	@echo ""
	@echo "FRONTEND UI COMMANDS (gurukul-ui):"
	@awk 'BEGIN {FS = ":.*?## "} !/MAKEFILE_LIST/ && index($$2, "[UI]") {printf "  \033[36m%-25s\033[0m %s\n", $$1, substr($$2, 6)}' $(MAKEFILE_LIST) | sort
	@echo ""
	@echo "MICROSERVICE COMMANDS (Per-service lifecycle: <service>-<action>):"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>-up" "Build and start service container in Docker"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>-down" "Stop and remove service container"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>-restart" "Clean restart of service container"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>-build" "Package jar and build Docker image for service"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>-test" "Run Testcontainers integration & unit tests"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>-clean" "Clean build artifacts for service"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>-run" "Run service locally with Spring Boot"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>-logs" "Stream live logs for service container"
	@printf "  \033[36m%-25s\033[0m %s\n" "<service>" "Shortcut for <service>-up (e.g. make auth-service)"
	@echo ""
	@echo "COMPOSITION EXAMPLES:"
	@echo "  make auth-service infra up     Start both auth-service and infra"
	@echo "  make up                        Start infra + all detected microservices"
	@echo "  make down                      Stop all microservices + infra"
	@echo "  make test                      Run tests for all microservices"
	@echo "  make test SERVICE=auth-service Run tests for a specific service"
	@echo ""
	@echo "HELPERS & TOOLS:"
	@awk 'BEGIN {FS = ":.*?## "} !/MAKEFILE_LIST/ && index($$2, "[TOOL]") {printf "  \033[36m%-25s\033[0m %s\n", $$1, substr($$2, 8)}' $(MAKEFILE_LIST) | sort
	@echo "====================================================================="

# ---------------------------------------------------------------------
# Global Commands (Multi-service & Full Stack)
# ---------------------------------------------------------------------
up: infra-up apps-up ## [GLOBAL] Start full stack (infra + all microservices)
	@echo "---------------------------------------------------------------------"
	@echo "Stack is running:"
	@echo "  Keycloak:       http://localhost:8081 (Admin: admin/admin)"
	@echo "  Registry Service:     http://localhost:8761 (Health: http://localhost:8761/actuator/health)"
	@echo "  Gateway Service:      http://localhost:8080 (Health: http://localhost:8080/actuator/health)"
	@echo "  Auth Service:         http://localhost:8040 (Health: http://localhost:8040/actuator/health)"
	@echo "  Course Service:       http://localhost:8041 (Health: http://localhost:8041/actuator/health)"
	@echo "  Subscription Service: http://localhost:8042 (Health: http://localhost:8042/actuator/health)"
	@echo "  Quiz Service:         http://localhost:8043 (Health: http://localhost:8043/actuator/health)"
	@echo "  Resource Service:     http://localhost:8044 (Health: http://localhost:8044/actuator/health)"
	@echo "  Gurukul UI:           http://localhost:3000 (Health: http://localhost:3000/health)"
	@echo "---------------------------------------------------------------------"

down: apps-down infra-down ## [GLOBAL] Stop and remove all containers (apps + infra)

local-up: up tunnel-up ## [GLOBAL] Start local stack (infra + all microservices + Cloudflare Tunnel)
	@echo "  Public Tunnel:        https://gurukul73.dpdns.org"
	@echo "---------------------------------------------------------------------"

local-down: tunnel-down down ## [GLOBAL] Stop local stack (Cloudflare Tunnel + all microservices + infra)

demo-up: ## [GLOBAL] One-command Codespace/demo start (infra + Keycloak init + apps + Cloudflare Tunnel)
	@if [ ! -f .env ]; then echo "Missing .env! Create .env with CLOUDFLARE_TUNNEL_TOKEN first."; exit 1; fi
	docker compose --env-file .env -f infra/docker-compose.yml up -d
	@echo "Waiting for Keycloak on :8081..."
	@until curl -sf http://localhost:8081/realms/master/.well-known/openid-configuration >/dev/null 2>&1; do sleep 2; done
	@bash infra/init-keycloak.sh
	COMPOSE_PARALLEL_LIMIT=2 docker compose --env-file .env -f apps/docker-compose.yml up -d --build
	@echo "---------------------------------------------------------------------"
	@echo "  Demo is LIVE: https://gurukul73.dpdns.org (sateesh / admin123)"
	@echo "---------------------------------------------------------------------"

demo-down: local-down ## [GLOBAL] Stop demo stack (Cloudflare Tunnel + all microservices + infra)

local-prune: local-down ## [GLOBAL] Prune local images/containers/cache (keeps DB volumes) and rebuild from scratch
	docker system prune -a -f && docker builder prune -a -f
	@$(MAKE) local-up

local-reset: local-down ## [GLOBAL] Wipe all local containers, images, cache, and DB volumes, then rebuild from scratch
	docker system prune -a --volumes -f && docker builder prune -a -f
	@$(MAKE) local-up

prod-up: ## [GLOBAL] Start production stack using .env.prod and docker-compose.prod.yml (no exposed DB/internal ports)
	@ENV_FILE=$${ENV_FILE:-.env.prod}; \
	if [ ! -f "$$ENV_FILE" ]; then echo "Missing $$ENV_FILE (copy .env.prod.example to $$ENV_FILE first)"; exit 1; fi; \
	docker compose --env-file "$$ENV_FILE" -f infra/docker-compose.yml up -d; \
	docker compose --env-file "$$ENV_FILE" -f apps/docker-compose.yml -f apps/docker-compose.prod.yml up -d --build

prod-down: ## [GLOBAL] Stop production stack
	@ENV_FILE=$${ENV_FILE:-.env.prod}; \
	docker compose --env-file "$$ENV_FILE" -f apps/docker-compose.yml -f apps/docker-compose.prod.yml down; \
	docker compose --env-file "$$ENV_FILE" -f infra/docker-compose.yml down

restart: down up ## [GLOBAL] Clean restart of the entire stack

build: ## [GLOBAL] Build all microservices (or pass SERVICE=<name>)
ifdef SERVICE
	cd $(SERVICE) && ./mvnw clean package -DskipTests
	docker compose -f apps/docker-compose.yml build $(SERVICE)
else
	@for svc in $(SERVICES); do \
		echo "=== Building $$svc ==="; \
		(cd $$svc && ./mvnw clean package -DskipTests) || exit 1; \
	done
	docker compose -f apps/docker-compose.yml build
endif

test: ## [GLOBAL] Run tests for all microservices (or pass SERVICE=<name>)
ifdef SERVICE
	cd $(SERVICE) && ./mvnw test
else
	@for svc in $(SERVICES); do \
		echo "=== Running tests for $$svc ==="; \
		(cd $$svc && ./mvnw test) || exit 1; \
	done
endif

clean: ## [GLOBAL] Clean build targets for all microservices (or pass SERVICE=<name>)
ifdef SERVICE
	cd $(SERVICE) && ./mvnw clean
else
	@for svc in $(SERVICES); do \
		echo "=== Cleaning $$svc ==="; \
		(cd $$svc && ./mvnw clean) || exit 1; \
	done
endif

ps: ## [GLOBAL] Check status of all containers (infra + applications)
	@echo "=== Infrastructure Containers ==="
	@docker compose -f infra/docker-compose.yml ps
	@echo ""
	@echo "=== Application Containers ==="
	@docker compose -f apps/docker-compose.yml ps

health: ## [GLOBAL] Query health endpoints for all services
	@echo "=== registry-service (8761) ==="
	@curl -s http://localhost:8761/actuator/health | jq . || curl -i http://localhost:8761/actuator/health
	@echo ""
	@echo "=== gatway-service (8080) ==="
	@curl -s http://localhost:8080/actuator/health | jq . || curl -i http://localhost:8080/actuator/health
	@echo ""
	@echo "=== auth-service (8040) ==="
	@curl -s http://localhost:8040/actuator/health | jq . || curl -i http://localhost:8040/actuator/health
	@echo ""
	@echo "=== course-service (8041) ==="
	@curl -s http://localhost:8041/actuator/health | jq . || curl -i http://localhost:8041/actuator/health
	@echo ""
	@echo "=== subscription-service (8042) ==="
	@curl -s http://localhost:8042/actuator/health | jq . || curl -i http://localhost:8042/actuator/health
	@echo ""
	@echo "=== quiz-service (8043) ==="
	@curl -s http://localhost:8043/actuator/health | jq . || curl -i http://localhost:8043/actuator/health
	@echo ""
	@echo "=== resource-service (8044) ==="
	@curl -s http://localhost:8044/actuator/health | jq . || curl -i http://localhost:8044/actuator/health
	@echo ""
	@echo "=== gurukul-ui (3000) ==="
	@curl -s http://localhost:3000/health | jq . || curl -i http://localhost:3000/health

# Application Compose generic targets
apps-up: ## [GLOBAL] Start all application containers (or pass SERVICE=<name>)
ifdef SERVICE
	docker compose --env-file .env -f apps/docker-compose.yml up -d --build $(SERVICE)
else
	docker compose --env-file .env -f apps/docker-compose.yml up -d --build
endif

tunnel-up: ## [GLOBAL] Start Cloudflare Tunnel (reads CLOUDFLARE_TUNNEL_TOKEN from .env)
	docker compose --env-file .env -f apps/docker-compose.yml up -d cloudflared

tunnel-down: ## [GLOBAL] Stop Cloudflare Tunnel
	docker compose --env-file .env -f apps/docker-compose.yml stop cloudflared && docker compose -f apps/docker-compose.yml rm -f cloudflared

tunnel-logs: ## [GLOBAL] View Cloudflare Tunnel logs
	docker compose --env-file .env -f apps/docker-compose.yml logs -f cloudflared

apps-down: ## [GLOBAL] Stop all application containers (or pass SERVICE=<name>)
ifdef SERVICE
	docker compose -f apps/docker-compose.yml stop $(SERVICE) && docker compose -f apps/docker-compose.yml rm -f $(SERVICE)
else
	docker compose -f apps/docker-compose.yml down
endif

apps-logs: ## [GLOBAL] View logs for all application containers
ifdef SERVICE
	docker compose -f apps/docker-compose.yml logs -f $(SERVICE)
else
	docker compose -f apps/docker-compose.yml logs -f
endif

# ---------------------------------------------------------------------
# Infrastructure Commands (PostgreSQL, MongoDB & Keycloak)
# ---------------------------------------------------------------------
infra-up: ## [INFRA] Start infrastructure containers (PostgreSQL + MongoDB + Keycloak)
	@if [ -f .env ]; then docker compose --env-file .env -f infra/docker-compose.yml up -d; else docker compose -f infra/docker-compose.yml up -d; fi

infra-down: ## [INFRA] Stop infrastructure containers
	docker compose -f infra/docker-compose.yml down

infra-restart: infra-down infra-up ## [INFRA] Restart infrastructure containers

infra-logs: ## [INFRA] View live logs for infrastructure containers
	docker compose -f infra/docker-compose.yml logs -f

infra-ps: ## [INFRA] View status of infrastructure containers
	docker compose -f infra/docker-compose.yml ps

smoke-test: ## [INFRA] Run smoke tests against infra DBs, Keycloak, and running services
	@bash infra/smoke-test.sh

perf-test: ## [INFRA] Run observability, circuit-breaker, and performance benchmarks across all services
	@bash infra/perf-test.sh

load-test: ## [INFRA] Run Grafana k6 load & rate-limit test (override TOTAL_REQUESTS=100000 VUS=100)
	@docker run --rm --network host \
		-v "$(CURDIR)/infra/k6:/scripts:ro" \
		-e TOTAL_REQUESTS=$${TOTAL_REQUESTS:-5000} \
		-e VUS=$${VUS:-50} \
		grafana/k6:latest run /scripts/load-test.js
	@docker exec gurukul-redis-service redis-cli DEL "bot:block:ip:198.51.100.250" "bot:fail:ip:198.51.100.250" >/dev/null 2>&1 || true

load-test-100k: ## [INFRA] Run 1 lakh (100,000) request Grafana k6 load & rate-limit stress test
	@$(MAKE) load-test TOTAL_REQUESTS=100000 VUS=100

# Alias for composition: 'make infra' or 'make auth-service infra up'
infra: infra-up

# ---------------------------------------------------------------------
# Dynamic Per-Service Rules Generator
# Generates <service>-up, <service>-down, <service>-build,
# <service>-test, <service>-clean, <service>-run, <service>-logs
# ---------------------------------------------------------------------
define SERVICE_RULES
$(1)-build:
	cd $(1) && ./mvnw clean package -DskipTests
	docker compose -f apps/docker-compose.yml build $(1)

$(1)-test:
	cd $(1) && ./mvnw test

$(1)-clean:
	cd $(1) && ./mvnw clean

$(1)-run:
	cd $(1) && ./mvnw spring-boot:run

$(1)-up: infra-up
	docker compose -f apps/docker-compose.yml up -d --build $(1)

$(1)-down:
	docker compose -f apps/docker-compose.yml stop $(1) && docker compose -f apps/docker-compose.yml rm -f $(1)

$(1)-restart: $(1)-down $(1)-up

$(1)-logs:
	docker compose -f apps/docker-compose.yml logs -f $(1)

# Service name target (e.g. 'make $(1)' or 'make $(1) infra up')
$(1): $(1)-up
endef

$(foreach svc,$(SERVICES),$(eval $(call SERVICE_RULES,$(svc))))

# ---------------------------------------------------------------------
# Backend Microservices Commands (All Java Services)
# ---------------------------------------------------------------------
backend-build: ## [BACKEND] Build jars and Docker images for all backend services
	@for svc in $(SERVICES); do \
		echo "=== Building $$svc ==="; \
		(cd $$svc && ./mvnw clean package -DskipTests) || exit 1; \
	done
	docker compose -f apps/docker-compose.yml build $(SERVICES)

backend-test: ## [BACKEND] Run unit & integration tests for all backend services
	@for svc in $(SERVICES); do \
		echo "=== Running tests for $$svc ==="; \
		(cd $$svc && ./mvnw test) || exit 1; \
	done

backend-up: ## [BACKEND] Start all backend microservice containers in Docker
	docker compose -f apps/docker-compose.yml up -d --build $(SERVICES)

backend-down: ## [BACKEND] Stop and remove all backend microservice containers
	docker compose -f apps/docker-compose.yml stop $(SERVICES) && docker compose -f apps/docker-compose.yml rm -f $(SERVICES)

backend-restart: backend-down backend-up ## [BACKEND] Clean restart of all backend microservice containers

backend-logs: ## [BACKEND] Stream live logs for all backend microservice containers
	docker compose -f apps/docker-compose.yml logs -f $(SERVICES)

backend-ps: ## [BACKEND] View status of backend microservice containers
	docker compose -f apps/docker-compose.yml ps $(SERVICES)

backend: backend-up ## [BACKEND] Shortcut for backend-up (start all backend services)

# ---------------------------------------------------------------------
# Frontend UI Commands (gurukul-ui)
# ---------------------------------------------------------------------
ui-build: ## [UI] Build gurukul-ui production bundle and Docker image
	cd gurukul-ui && npm run lint && npm run build
	docker compose -f apps/docker-compose.yml build gurukul-ui

ui-test: ## [UI] Run gurukul-ui lint and unit tests
	cd gurukul-ui && npm run lint && npm test -- --run

ui-up: ## [UI] Start gurukul-ui container in Docker
	docker compose -f apps/docker-compose.yml up -d --build gurukul-ui

ui-down: ## [UI] Stop and remove gurukul-ui container
	docker compose -f apps/docker-compose.yml stop gurukul-ui && docker compose -f apps/docker-compose.yml rm -f gurukul-ui

ui-restart: ui-down ui-up ## [UI] Restart gurukul-ui container

ui-logs: ## [UI] Stream live logs for gurukul-ui container
	docker compose -f apps/docker-compose.yml logs -f gurukul-ui

ui-ps: ## [UI] View status of gurukul-ui container
	docker compose -f apps/docker-compose.yml ps gurukul-ui

ui-dev: ## [UI] Run gurukul-ui Vite dev server locally
	cd gurukul-ui && npm run dev

ui: ui-up ## [UI] Shortcut for ui-up (start gurukul-ui)

gurukul-ui: ui-up

# ---------------------------------------------------------------------
# Keycloak & Developer Helpers
# ---------------------------------------------------------------------
keycloak-token-client: ## [TOOL] Fetch Keycloak JWT using client_credentials grant
	@curl -s -X POST "http://localhost:8081/realms/gurukul/protocol/openid-connect/token" \
		-H "Content-Type: application/x-www-form-urlencoded" \
		-d "grant_type=client_credentials" \
		-d "client_id=auth-service" \
		-d "client_secret=gurukul-auth-service-secret-change-me" | jq -re 'if .access_token then .access_token else error(.error_description // .error // "Failed to fetch client token") end'

keycloak-token-user: ## [TOOL] Fetch Keycloak JWT using password grant for user sateesh
	@curl -s -X POST "http://localhost:8081/realms/gurukul/protocol/openid-connect/token" \
		-H "Content-Type: application/x-www-form-urlencoded" \
		-d "grant_type=password" \
		-d "client_id=auth-service" \
		-d "client_secret=gurukul-auth-service-secret-change-me" \
		-d "username=sateesh" \
		-d "password=password123" | jq -re 'if .access_token then .access_token else error(.error_description // .error // "Failed to fetch user token: user sateesh may not exist in Keycloak. Run make keycloak-init-user") end'

keycloak-init-user: ## [TOOL] Provision default admin user 'sateesh' and roles in Keycloak
	@echo "Provisioning user 'sateesh' in Keycloak realm 'gurukul'..."
	@ADMIN_TOKEN=$$(curl -s -X POST "http://localhost:8081/realms/master/protocol/openid-connect/token" \
		-d "grant_type=password" \
		-d "client_id=admin-cli" \
		-d "username=admin" \
		-d "password=admin" | jq -r .access_token); \
	if [ -z "$$ADMIN_TOKEN" ] || [ "$$ADMIN_TOKEN" = "null" ]; then \
		echo "Error: Unable to connect to Keycloak admin API at http://localhost:8081"; exit 1; \
	fi; \
	curl -s -X POST -H "Authorization: Bearer $$ADMIN_TOKEN" -H "Content-Type: application/json" \
		-d '{"name": "ADMIN", "description": "Administrator role"}' \
		http://localhost:8081/admin/realms/gurukul/roles > /dev/null 2>&1 || true; \
	curl -s -X POST -H "Authorization: Bearer $$ADMIN_TOKEN" -H "Content-Type: application/json" \
		-d '{"name": "GURUKUL_ADMIN", "description": "Gurukul Super Administrator role"}' \
		http://localhost:8081/admin/realms/gurukul/roles > /dev/null 2>&1 || true; \
	USER_ID=$$(curl -s -H "Authorization: Bearer $$ADMIN_TOKEN" "http://localhost:8081/admin/realms/gurukul/users?username=sateesh" | jq -r '.[0].id // empty'); \
	if [ -z "$$USER_ID" ]; then \
		curl -s -X POST -H "Authorization: Bearer $$ADMIN_TOKEN" -H "Content-Type: application/json" \
			-d '{"username": "sateesh", "enabled": true, "email": "sateesh@gurukul.com", "firstName": "Sateesh", "lastName": "Kumar", "emailVerified": true, "credentials": [{"type": "password", "value": "password123", "temporary": false}]}' \
			http://localhost:8081/admin/realms/gurukul/users; \
		USER_ID=$$(curl -s -H "Authorization: Bearer $$ADMIN_TOKEN" "http://localhost:8081/admin/realms/gurukul/users?username=sateesh" | jq -r '.[0].id // empty'); \
	else \
		curl -s -X PUT -H "Authorization: Bearer $$ADMIN_TOKEN" -H "Content-Type: application/json" \
			-d '{"type": "password", "value": "password123", "temporary": false}' \
			http://localhost:8081/admin/realms/gurukul/users/$$USER_ID/reset-password; \
	fi; \
	ROLES=$$(curl -s -H "Authorization: Bearer $$ADMIN_TOKEN" http://localhost:8081/admin/realms/gurukul/roles | jq '[.[] | select(.name == "ADMIN" or .name == "GURUKUL_ADMIN")]'); \
	curl -s -X POST -H "Authorization: Bearer $$ADMIN_TOKEN" -H "Content-Type: application/json" \
		-d "$$ROLES" \
		http://localhost:8081/admin/realms/gurukul/users/$$USER_ID/role-mappings/realm > /dev/null 2>&1 || true; \
	echo "User 'sateesh' successfully configured in Keycloak with ADMIN & GURUKUL_ADMIN roles."

git-status: ## [TOOL] Display git working tree status
	git status

# ---------------------------------------------------------------------
# Phony Targets Declaration
# ---------------------------------------------------------------------
.PHONY: help up down local-up local-down prod-up prod-down restart build test clean ps health smoke-test perf-test load-test load-test-100k \
        tunnel-up tunnel-down tunnel-logs \
        infra infra-up infra-down infra-restart infra-logs infra-ps \
        backend backend-up backend-down backend-restart backend-build backend-test backend-logs backend-ps \
        apps-up apps-down apps-logs \
        ui ui-build ui-test ui-up ui-down ui-restart ui-logs ui-ps ui-dev gurukul-ui \
        keycloak-token-client keycloak-token-user keycloak-init-user git-status \
        $(SERVICES) \
        $(foreach svc,$(SERVICES),$(svc)-up $(svc)-down $(svc)-build $(svc)-test $(svc)-clean $(svc)-run $(svc)-logs $(svc)-restart)