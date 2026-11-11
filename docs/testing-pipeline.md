# Testing Pipeline – Backend

The pipelines run automatically on **GitHub Actions**, on Linux computers (Ubuntu) in the cloud.
You see every run in the GitHub repository under the **Actions** tab.
Both pipelines can also be started by hand there with **Run workflow**.

## PR Gate (`.github/workflows/pr-gate.yml`)

**Runs when:** a pull request to `main` is opened or updated. A new push stops the old run.

**Purpose:** test every change before it goes into `main`.

| Job               | What it does                                                         | How                                       |
|-------------------|----------------------------------------------------------------------|-------------------------------------------|
| Warm up Caches    | Downloads Java and all libraries once, so the next jobs are faster.  | `./mvnw dependency:go-offline`            |
| Unit Tests        | Tests small pieces of code alone. Saves a report if a test fails.    | `./mvnw verify -DskipITs`                 |
| Integration Tests | Tests that the parts work together, e.g. server and database. Saves a report if a test fails. | `./mvnw verify -DskipUTs` |

Order: **Warm up Caches** first, then **Unit Tests** and **Integration Tests** at the same time.

## Main (`.github/workflows/main.yml`)

**Runs when:** a change is merged into `main`.

**Purpose:** test the server again on `main`, build it and publish it.

| Job                               | What it does                                                                 | How                                  |
|-----------------------------------|------------------------------------------------------------------------------|--------------------------------------|
| Unit Tests                        | Same as in the PR Gate. Saves a report if a test fails.                      | `./mvnw verify -DskipITs`            |
| Integration Tests                 | Same as in the PR Gate. Saves a report if a test fails.                      | `./mvnw verify -DskipUTs`            |
| Package JAR                       | Builds the server as one `.jar` file. Downloadable on the run page for 14 days. | `./mvnw clean package -DskipTests` |
| Build and publish Docker image    | Builds a Docker image of the server and uploads it to `ghcr.io`, tagged `main`, the short commit code and `latest`. | `docker/build-push-action` |

All four jobs run at the same time. The build and the Docker image do not wait for the tests: a failing test turns the run red, but the image is still published.
