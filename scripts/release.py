import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET
import zipfile

STABLE = re.compile(r"v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)")
NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def plan(tags, project_version, branch, manual_tag=""):
    versions = [tuple(map(int, match.groups())) for tag in tags
                if tag != manual_tag and (match := STABLE.fullmatch(tag))]
    if versions:
        base = max(versions)
    else:
        match = re.fullmatch(r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:-SNAPSHOT)?", project_version)
        if not match:
            raise ValueError("Project version must be MAJOR.MINOR.PATCH or MAJOR.MINOR.PATCH-SNAPSHOT")
        base = tuple(map(int, match.groups()))
    major, minor, patch = base
    if manual_tag:
        if not STABLE.fullmatch(manual_tag) or manual_tag != f"v{major + 1}.0.0":
            raise ValueError(f"Expected: v{major + 1}.0.0")
        if manual_tag not in tags:
            raise ValueError("The manual release tag must already exist")
        return manual_tag[1:]
    if branch.startswith("feature/") and branch != "feature/":
        return f"{major}.{minor + 1}.0"
    if any(branch.startswith(prefix) and branch != prefix for prefix in ("fix/", "bugfix/")):
        return f"{major}.{minor}.{patch + 1}"
    return ""


def project_version():
    return ET.parse("pom.xml").getroot().find("m:version", NS).text


def resolve():
    event = os.environ["GITHUB_EVENT_NAME"]
    manual = os.environ.get("RELEASE_TAG", "")
    if event == "workflow_dispatch" and not manual:
        raise ValueError("Manual runs require a major release tag")
    if event != "workflow_dispatch" and manual:
        raise ValueError("A release tag is only allowed for manual runs")
    if event not in ("push", "workflow_dispatch"):
        raise ValueError("Only branch pushes and manual runs are supported")
    if event == "push" and os.environ.get("GITHUB_REF_TYPE") != "branch":
        raise ValueError("Tag pushes cannot create releases")
    tags = git("tag", "--list").splitlines()
    commit = git("rev-parse", "--verify", f"refs/tags/{manual}^{{commit}}") if manual and STABLE.fullmatch(manual) else os.environ["GITHUB_SHA"]
    if manual:
        pom = ET.fromstring(git("show", f"{commit}:pom.xml"))
        fallback = pom.find("m:version", NS).text
    else:
        fallback = project_version()
    version = plan(tags, fallback, os.environ["GITHUB_REF_NAME"], manual)
    if version and os.environ.get("GITHUB_RUN_ATTEMPT", "1") != "1":
        raise ValueError("Release reruns are blocked; see recovery instructions in docs/artifact-management.md")
    with open(os.environ["GITHUB_OUTPUT"], "a") as output:
        output.write(f"version={version or fallback}\ncommit={commit}\nrelease={'true' if version else 'false'}\nmanual={'true' if manual else 'false'}\n")


def set_version(version):
    if not STABLE.fullmatch("v" + version):
        raise ValueError("Invalid release version")
    path = Path("pom.xml")
    text = path.read_text()
    before, after = text.split("</parent>", 1)
    after, count = re.subn(r"<version>[^<]+</version>", f"<version>{version}</version>", after, count=1)
    if count != 1:
        raise ValueError("Project version is missing")
    path.write_text(before + "</parent>" + after)
    path = Path("src/main/resources/application.yml")
    text, count = re.subn(r"(?m)^  version: .+$", f"  version: {version}", path.read_text())
    if count != 1:
        raise ValueError("app.version is missing or is not unique")
    path.write_text(text)


def bundle(version, commit):
    jars = list(Path("target").glob("med-due-backend-*.jar"))
    expected = f"med-due-backend-{version}.jar"
    if len(jars) != 1 or jars[0].name != expected or jars[0].stat().st_size == 0:
        raise ValueError("Expected exactly one non-empty JAR with the correct version")
    with zipfile.ZipFile(jars[0]) as jar:
        if jar.testzip() is not None:
            raise ValueError("Corrupted JAR")
        info = jar.read("BOOT-INF/classes/META-INF/build-info.properties").decode()
        pom = jar.read("META-INF/maven/com.medapp/med-due-backend/pom.properties").decode()
        app = jar.read("BOOT-INF/classes/application.yml").decode()
        if f"build.version={version}" not in info.splitlines() or f"version={version}" not in pom.splitlines() or f"  version: {version}" not in app.splitlines():
            raise ValueError("Embedded JAR version does not match")
    dest = Path("dist")
    dest.mkdir(exist_ok=True)
    (dest / expected).write_bytes(jars[0].read_bytes())
    metadata = {"version": version, "commit": commit,
                "build_number": os.environ["GITHUB_RUN_NUMBER"],
                "run_id": os.environ["GITHUB_RUN_ID"],
                "pipeline_url": f'{os.environ["GITHUB_SERVER_URL"]}/{os.environ["GITHUB_REPOSITORY"]}/actions/runs/{os.environ["GITHUB_RUN_ID"]}',
                "image": (f'ghcr.io/{os.environ["GITHUB_REPOSITORY"].lower()}:{version}'
                          if os.environ.get("IS_RELEASE", "true") == "true" else None)}
    (dest / "release-metadata.json").write_text(json.dumps(metadata, indent=2) + "\n")
    files = sorted(dest.iterdir())
    if {file.name for file in files} != {expected, "release-metadata.json"} or any(file.stat().st_size == 0 for file in files):
        raise ValueError("Incomplete artifact bundle")
    (dest / "SHA256SUMS").write_text("".join(f"{hashlib.sha256(file.read_bytes()).hexdigest()}  {file.name}\n" for file in files))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=["resolve", "set-version", "bundle"])
    parser.add_argument("--version")
    parser.add_argument("--commit")
    args = parser.parse_args()
    if args.command == "resolve":
        resolve()
    elif args.command == "set-version":
        set_version(args.version)
    else:
        bundle(args.version, args.commit)
