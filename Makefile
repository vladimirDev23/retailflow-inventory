SHELL := /bin/bash
.DEFAULT_GOAL := help

.PHONY: help format lint test unit-verify integration-test verify package sbom security compose-up compose-down smoke

help:
	@awk 'BEGIN {FS = ":.*##"; print "Usage: make <target>"} /^[a-zA-Z_-]+:.*##/ {printf "  %-20s %s\n", $$1, $$2}' $(MAKEFILE_LIST)

format: ## Format Java sources
	./mvnw spotless:apply

lint: ## Run formatting and static checks
	./mvnw -DskipTests spotless:check checkstyle:check

test: ## Run unit tests
	./mvnw test

unit-verify: ## Run local gates without Docker-backed integration tests
	./mvnw clean verify -DskipITs

integration-test: ## Run integration tests (Docker required)
	./mvnw verify

verify: ## Run the complete quality gate
	./mvnw clean verify

package: ## Build the executable JAR
	./mvnw -DskipTests package

sbom: ## Generate the CycloneDX SBOM
	./mvnw -DskipTests generate-resources

security: ## Scan dependencies for high-severity vulnerabilities
	./mvnw -DskipTests -Psecurity-scan verify

compose-up: ## Start the complete local stack
	@test -f .env || (echo "Copy .env.example to .env first" && exit 1)
	docker compose up --build -d

compose-down: ## Stop the local stack
	docker compose down --remove-orphans

smoke: ## Verify API liveness
	./scripts/smoke-test.sh
