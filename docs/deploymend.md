# Deployment Practice (5.1)

## Strategy Evaluation

| Strategy | Evaluation |
| --- | --- |
| Recreate Deployment | Replaces the running JAR and restarts the service. Suitable for a single test server. |
| Rolling Updates | Requires multiple application instances and traffic management. Unnecessary for the current test environment. |
| Blue-Green Deployment | Requires two separate environments, resulting in additional infrastructure and maintenance costs. |

Recreate Deployment was selected because MedDue operates on a single
NixOS test server. Short interruptions during deployment are acceptable.

## Deployment Process

1. Changes are integrated into the repository.
2. The CI pipeline validates the source code and executes automated tests.
3. A version tag is created according to the existing versioning strategy.
4. The release pipeline builds and publishes the executable Spring Boot JAR.
5. The NixOS server automatically detects the new release tag.
6. The corresponding release artifact is retrieved once available.
7. The backend service is restarted with the new version.
8. The deployment is verified using service logs and an API health check.

The backend is available at https://test.meddue.ch.

## Required Tools

- Git for source code and version management.
- CI/CD pipelines for automated validation and artifact creation.
- A release repository for versioned JAR artifacts.
- NixOS for server infrastructure management.
- systemd for application lifecycle management.
- The existing server-side tag watcher for automated deployment.

## Consistent Application

All test deployments follow the same automated, tag-based process.
Failed builds must not be deployed.

Published artifacts must not be modified or replaced manually.
Each deployment must remain traceable to its Git tag, commit and
pipeline execution.

## Rollback

If a deployment fails, the previous working JAR version should be
restored and the backend service restarted.

Database migrations must remain compatible with the restored version.
Restoring a JAR does not automatically restore database contents.

## Verification

The following evidence demonstrates the deployment process:

- Successful CI/CD pipeline execution.
- Published and versioned JAR artifact.
- Server-side deployment logs.
- Successful API request to the test environment.

