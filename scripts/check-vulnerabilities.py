#!/usr/bin/env python3
"""Check resolved Maven dependencies in CycloneDX JSON against OSV.dev.

Exit 1 for known vulnerabilities and 2 for an incomplete/failed scan.
Only package coordinates and versions are sent to the public OSV API.
"""
import json
from pathlib import Path
import sys
from urllib.request import Request, urlopen


def packages(bom):
    if bom.get("bomFormat") != "CycloneDX":
        raise ValueError("Expected a CycloneDX BOM")
    result = set()
    for component in bom.get("components", []):
        if component.get("type") != "library":
            continue
        group, name, version = (component.get(k) for k in ("group", "name", "version"))
        if not all(isinstance(v, str) and v for v in (group, name, version)):
            raise ValueError("Library missing Maven coordinates or version")
        result.add((group + ":" + name, version))
    if not result:
        raise ValueError("BOM has no library dependencies; refusing an empty scan")
    return sorted(result)


def query(payload):
    request = Request("https://api.osv.dev/v1/querybatch",
                      data=json.dumps({"queries": payload}).encode(),
                      headers={"Content-Type": "application/json"})
    with urlopen(request, timeout=60) as response:
        return json.load(response)


def scan(dependencies, request=query):
    findings = []
    for start in range(0, len(dependencies), 100):
        batch = dependencies[start:start + 100]
        pending = [{"package": {"ecosystem": "Maven", "name": name}, "version": version}
                   for name, version in batch]
        coordinates = list(batch)
        while pending:
            results = request(pending).get("results")
            if not isinstance(results, list) or len(results) != len(pending):
                raise ValueError("Incomplete OSV response")
            next_queries, next_coordinates = [], []
            for coordinate, item, result in zip(coordinates, pending, results):
                if not isinstance(result, dict) or result.get("error"):
                    raise ValueError("OSV returned an error for " + str(coordinate))
                for vulnerability in result.get("vulns", []):
                    findings.append({"package": coordinate[0], "version": coordinate[1],
                                     "id": vulnerability["id"]})
                token = result.get("next_page_token")
                if token:
                    if token == item.get("page_token"):
                        raise ValueError("OSV repeated a pagination token")
                    next_queries.append(dict(item, page_token=token))
                    next_coordinates.append(coordinate)
            pending, coordinates = next_queries, next_coordinates
    return findings


def main():
    try:
        dependencies = packages(json.loads(Path(sys.argv[1]).read_text()))
        findings = scan(dependencies)
        report = {"packages_checked": len(dependencies), "findings": findings}
        Path("target").mkdir(exist_ok=True)
        Path("target/security-report.json").write_text(json.dumps(report, indent=2) + "\n")
        for finding in findings:
            print("{package}@{version}: {id}".format(**finding))
        print(f"Checked {len(dependencies)} resolved packages; {len(findings)} findings.")
        return 1 if findings else 0
    except (OSError, ValueError, KeyError, TypeError, IndexError) as error:
        print(f"Security scan incomplete: {error}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
