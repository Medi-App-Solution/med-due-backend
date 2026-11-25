# Code Guidelines – Backend

We check the code style automatically, so reviews can focus on logic instead of spaces and braces.
Two tools do the work. Both run locally with the Maven Wrapper and in the pipeline.

| Tool | What it checks | Config |
|------|----------------|--------|
| [Spotless](https://github.com/diffplug/spotless) with [palantir-java-format](https://github.com/palantir/palantir-java-format) | Formatting: indentation (4 spaces), line length (120), import order, unused imports, trailing whitespace | `pom.xml` (`spotless-maven-plugin`) |
| [Checkstyle](https://checkstyle.org/) | Rules a formatter cannot fix: naming, star imports, empty `catch` blocks, `equals` without `hashCode`, missing braces, method length, complexity | `config/checkstyle/checkstyle.xml` |

Formatting rules live only in Spotless. Checkstyle does not check formatting, so the two tools never disagree.

## Run it locally

```bash
./mvnw spotless:apply     # format all Java files (changes files)
./mvnw spotless:check     # only check formatting, as the pipeline does
./mvnw checkstyle:check   # check the Checkstyle rules
```

Run `./mvnw spotless:apply checkstyle:check` before you push. The checks are not part of `./mvnw verify`, so tests and `spring-boot:run` still work while code is not formatted yet.

### IntelliJ IDEA

- Install the **palantir-java-format** plugin and enable it in *Settings → palantir-java-format*. *Reformat Code* then gives the same result as Spotless.
- Optional: install the **CheckStyle-IDEA** plugin and point it to `config/checkstyle/checkstyle.xml` to see findings while typing.

## Pipeline

`.github/workflows/lint.yml` runs on every pull request to `main`, on every push to `main`, once a week (Monday 06:00 UTC) and by hand with **Run workflow**.

| Job | What it does | How |
|-----|--------------|-----|
| Formatting (Spotless) | Fails if a Java file is not formatted. | `./mvnw spotless:check` |
| Code Rules (Checkstyle) | Fails on any Checkstyle finding. Uploads `checkstyle-result.xml` on failure. | `./mvnw checkstyle:check` |

Both jobs run at the same time. A failing job blocks the pull request once the job is marked as a required status check in the branch protection of `main`.

The weekly run checks the whole code base on `main`, so we notice when a tool or rule update finds new problems.

## Rules

The full list is in `config/checkstyle/checkstyle.xml`. Short version:

- **Imports:** no `*` imports, no unused or duplicate imports.
- **Naming:** `camelCase` for methods, fields, parameters and variables; `PascalCase` for types; lower-case packages.
- **Bug prevention:** no empty `catch`, no `==` on strings, `equals` and `hashCode` together, `default` in every `switch`, no fall-through.
- **Readability:** braces around every `if`/`for`/`while` body, one statement per line, no assignment inside expressions.
- **Size:** methods up to 80 lines, up to 7 parameters, cyclomatic complexity up to 10, `if` nesting up to 3.

## Exceptions

Do not turn a rule off for the whole project to fix one place. If a finding is really wrong, suppress it at the place and explain why:

```java
@SuppressWarnings("checkstyle:ParameterNumber") // mirrors the external API payload 1:1
```

To change a rule for everyone, open a pull request that changes `config/checkstyle/checkstyle.xml` and says why.

## Updating the tools

The versions are pinned as properties in `pom.xml` (`spotless-maven-plugin.version`, `palantir-java-format.version`, `maven-checkstyle-plugin.version`, `checkstyle.version`). After an update, run `./mvnw spotless:apply checkstyle:check` and commit the reformatted files in the same pull request.
