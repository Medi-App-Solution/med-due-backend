SHELL := /bin/bash
.DEFAULT_GOAL := help

MVN ?= ./mvnw
COMPOSE ?= docker compose
IMAGE ?= med-due-backend:local
JAVA_VERSION ?= 25
TAG ?=

.PHONY: help env env-check lint format build test test-unit test-it release-tests db-up db-down db-logs run docker-build ci release clean

help: ## List available targets
	@awk 'BEGIN {FS = ":.*## "} /^[a-zA-Z_-]+:.*## / {printf "  %-14s %s\n", $$1, $$2}' $(MAKEFILE_LIST)

env: ## Create .env with generated passwords when missing
	@./scripts/setup-env.sh init

env-check: ## Verify required runtime values in .env
	@./scripts/setup-env.sh check

lint: ## Check formatting and code rules
	$(MVN) spotless:check checkstyle:check

format: ## Apply formatting
	$(MVN) spotless:apply

build: ## Build the runnable JAR
	$(MVN) clean package

test: test-unit test-it ## Run unit and integration tests

test-unit: ## Run unit tests only
	$(MVN) verify -DskipITs

test-it: ## Run integration tests only (needs Docker)
	$(MVN) verify -DskipUTs

release-tests: ## Test the release scripts
	python3 -m unittest discover -s scripts/tests -v

db-up: env-check ## Start PostgreSQL
	$(COMPOSE) up -d --build

db-down: ## Stop PostgreSQL
	$(COMPOSE) down

db-logs: ## Follow PostgreSQL logs
	$(COMPOSE) logs -f postgres

run: env-check ## Start the application
	$(MVN) spring-boot:run

docker-build: ## Build the local container image
	docker build --build-arg JAVA_VERSION=$(JAVA_VERSION) -t $(IMAGE) .

ci: ## Run the local equivalent of the CI pipeline
	$(MAKE) release-tests
	$(MAKE) lint
	$(MAKE) test
	$(MAKE) build
	$(MAKE) docker-build

release: ## Trigger a major release: make release TAG=v2.0.0
	@test -n "$(TAG)" || { printf 'Set TAG, for example: make release TAG=v2.0.0\n' >&2; exit 1; }
	gh workflow run main.yml --ref main -f release_tag="$(TAG)"

clean: ## Remove build outputs
	$(MVN) clean
	rm -rf dist
