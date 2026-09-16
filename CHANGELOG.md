# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Basic Spring Boot backend project (Maven, Java 25, Spring Boot 4.1.1).
- Layered package structure (controller, service, repository, model, exception, config).
- `GET /api/v1/info` endpoint returning application information.
- Spring Boot Actuator endpoints (`health`, `info`).
- Global exception handler with a consistent JSON error response.
- README with architecture documentation and local setup instructions.
