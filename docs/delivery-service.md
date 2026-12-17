# Delivery Services (5.2)

## Infrastructure Services

The MedDue backend is deployed on an existing NixOS server.
The infrastructure provides the services required to build,
distribute and operate the application.

| Service | Responsibility |
| --- | --- |
| CI/CD Pipeline | Automated validation, testing and artifact creation. |
| Release Repository | Storage and distribution of versioned JAR artifacts. |
| NixOS | Declarative server infrastructure management. |
| systemd | Backend process management and logging. |
| Deployment Watcher | Automatic detection and deployment of new release tags. |
| HTTPS Endpoint | Secure access through https://test.meddue.ch. |
| Database | Persistent application data storage. |

## Infrastructure Automation

The following infrastructure automation tools were evaluated:

| Tool | Purpose | Decision |
| --- | --- | --- |
| Terraform | Provisioning and managing infrastructure resources. | Not required for the existing single-server infrastructure. |
| Ansible | Automated server configuration and software deployment. | Not required because NixOS already provides declarative configuration. |
| NixOS | Declarative operating system and service configuration. | Selected because it is already used by the existing infrastructure. |

Introducing Terraform or Ansible would duplicate existing
responsibilities and increase maintenance complexity.

The existing server-side deployment watcher handles automated
application delivery independently of infrastructure provisioning.

## Infrastructure Configuration

The infrastructure configuration is maintained separately from
the backend source code.

Server configuration repository:

https://gitlab.com/n.sch25/medi-app

Infrastructure directory:

    NixOS/Claude_Vorlagen/nixos-infra/

The NixOS configuration manages the required runtime environment
and backend services.

Infrastructure configuration changes must be versioned to ensure
reproducibility and maintainability.

## Security and Configuration

Environment-specific configuration and credentials must be managed
outside the application source code.

This includes:

- Database credentials.
- Authentication configuration.
- Release repository access credentials.
- TLS configuration.
- Backend environment variables.

Credentials must not be committed to the repository.

Mutable application artifacts must be stored outside the
immutable Nix store.

## Maintenance and Monitoring

The following commands can be used to inspect the server:

    systemctl list-units --type=service
    systemctl list-timers --all
    systemctl status <service>
    journalctl -u <service> -f

The deployment and application logs provide visibility into
successful deployments, service failures and runtime errors.

## Scalability

The current single-server infrastructure is sufficient for
the MedDue test environment.

If additional capacity or availability is required, the
infrastructure can be extended with:

- Multiple backend instances.
- A reverse proxy or load balancer.
- Increased database capacity.
- Centralized monitoring.

These components are currently not required and would introduce
unnecessary complexity.

## Pipeline Functionality

The server contains the configuration file
`/etc/nixOs/nixos-infra/hosts/test/default.nix`, which defines
the property `projekt.services.backend.version`.

A systemd service executes a Bash script that scans the GitHub
Container Registry (GHCR) for the latest stable backend version.
If a newer version is available, the script updates the property
and triggers a NixOS rebuild.

The systemd service and its corresponding timer are defined
directly in the NixOS configuration. The timer executes the
update service every 60 seconds, replacing the need for a
traditional cron job.

This allows the test environment to be automatically rebuilt
and deployed with the latest backend version without manual
intervention.

Deployment logs and timer executions can be monitored using
`journalctl` and `systemctl`, ensuring traceability and
visibility throughout the deployment process.