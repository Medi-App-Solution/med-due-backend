import base64
import json
import os
import urllib.error
import urllib.parse
import urllib.request


def get(url, headers=None, missing_ok=False):
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers=headers or {}), timeout=30) as response:
            return response.read()
    except urllib.error.HTTPError as error:
        if error.code == 404 and missing_ok:
            return None
        raise


def check(version):
    repo = os.environ["GITHUB_REPOSITORY"]
    token = os.environ["GH_TOKEN"]
    result = get(f'{os.environ["GITHUB_API_URL"]}/repos/{repo}/releases/tags/v{version}',
                 {"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json"}, True)
    if result is not None:
        raise ValueError("GitHub release already exists (drafts also reserve the version)")
    credentials = base64.b64encode(f'{os.environ["GITHUB_ACTOR"]}:{token}'.encode()).decode()
    query = urllib.parse.urlencode({"service": "ghcr.io", "scope": f"repository:{repo.lower()}:pull"})
    access = json.loads(get(f"https://ghcr.io/token?{query}", {"Authorization": f"Basic {credentials}"}))["token"]
    manifest = get(f"https://ghcr.io/v2/{repo.lower()}/manifests/{version}",
                   {"Authorization": f"Bearer {access}", "Accept": "application/vnd.oci.image.index.v1+json, application/vnd.oci.image.manifest.v1+json, application/vnd.docker.distribution.manifest.v2+json"}, True)
    if manifest is not None:
        raise ValueError("Container image version already exists")


if __name__ == "__main__":
    check(os.environ["VERSION"])
