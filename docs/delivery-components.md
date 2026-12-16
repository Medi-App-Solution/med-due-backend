# Delivery Components (5.3)

## Required Software Components

The following software components are required to build,
deliver and operate the MedDue backend.

| Component | Responsibility |
| --- | --- |
| Java SDK | Compiling and testing the backend application. |
| Java Runtime | Executing the Spring Boot application on NixOS. |
| Build Wrapper | Reproducible dependency resolution and application builds. |
| Spring Boot | Backend application framework. |
| Application Dependencies | Libraries declared in the build configuration. |
| Executable JAR | Deployable backend application artifact. |
| Database | Persistent application data storage. |
| systemd | Application execution and lifecycle management. |

## Dependency Management

Application dependencies are declared in the existing backend
build configuration.

The committed build wrapper ensures that developers and CI
runners use the same build tool version.

The Java version used by the CI pipeline must match the
requirements declared in the backend build configuration.

Dependencies are resolved automatically during pipeline execution.
Failed dependency resolution, compilation or automated tests
must prevent release publication.

## Build Pipeline

The existing CI/CD pipeline is responsible for:

1. Preparing the required Java environment.
2. Resolving application dependencies.
3. Compiling the backend source code.
4. Executing automated tests.
5. Packaging the executable Spring Boot JAR.
6. Publishing the versioned release artifact.

The application is built in CI and the resulting artifact
is delivered to the target environment.

The deployment server must not independently rebuild the
application from source code.

## Artifact Repository

Versioned JAR files are stored in the existing release
artifact repository.

The following artifact repository solutions were evaluated:

| Repository | Evaluation |
| --- | --- |
| GitHub Releases | Suitable for distributing versioned JAR artifacts. |
| GitLab Generic Package Registry | Suitable for storing standalone binary artifacts. |
| GitLab Container Registry | Suitable for OCI container images, but unnecessary for direct JAR deployment. |

A release-based artifact repository was selected because
the existing NixOS infrastructure executes the Spring Boot
JAR directly without requiring a container runtime.

## Artifact Versioning

Every published artifact must be associated with a unique
release tag according to the existing versioning strategy.

Example:

    v1.2.0
    ├── meddue-backend-1.2.0.jar
    └── SHA256SUMS

Published artifacts must remain immutable and traceable
to their corresponding source code version.

SHA-256 checksums should be generated during release
publication and verified before deployment.

## Environment Configuration

| Environment | Components |
| --- | --- |
| Local Development | Java SDK, build wrapper and local configuration. |
| CI/CD | Java SDK, build wrapper, dependencies and automated tests. |
| Test Server | Java Runtime, executable JAR, database and systemd. |

The NixOS server automatically detects new release tags
and retrieves the corresponding application artifact.

Environment-specific settings are provided through the
existing server configuration rather than being embedded
in the executable JAR.

## Consistency and Reproducibility

The same versioned artifact must be used throughout the
delivery process.

This ensures that:

- The deployed application corresponds to the tested build.
- Dependencies are resolved consistently.
- Every deployment is traceable to a release tag.
- Previous application versions remain available for rollback.
- Manual and unversioned deployments are avoided.

## Verification

The following evidence demonstrates consistent component delivery:

- Successful pipeline build and test execution.
- Versioned release artifact.
- Dependency and runtime configuration.
- Artifact checksum.
- Successful server-side deployment.