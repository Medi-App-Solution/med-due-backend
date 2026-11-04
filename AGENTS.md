### GitHub
Use Conventional Commits
Never commit to main and never close issues
The max you can do is push to a branch and open a PR, which will be reviewed and merged by the maintainers.

### Versions and dependencies
Always use the latest stable version of languages, frameworks, libraries,
databases, and container images. Check the official release source before adding
or updating a dependency; do not guess from memory. For example, verify the
current PostgreSQL release at https://www.postgresql.org/support/versioning/.

- Do not use preview, beta, RC, milestone, or snapshot releases unless explicitly requested.
- Prefer the latest stable framework BOM-managed version when one exists; do not override a managed dependency without checking compatibility.
- Pin exact stable versions in configuration files for reproducibility, and update them deliberately as part of the change.
- When a project pins an older version for a documented compatibility reason, record that reason next to the version.

### Architecture
Check README.md
