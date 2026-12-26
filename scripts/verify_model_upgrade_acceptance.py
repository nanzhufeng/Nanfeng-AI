#!/usr/bin/env python3
"""Check local evidence for a model upgrade on an installed release candidate."""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from urllib.parse import urlsplit

from verify_release_evidence_manifest import parse_utc, safe_relative_file, sha256_file


CATALOG = Path(__file__).resolve().parents[1] / "protocol/model-service/model-service-v1.json"
STAGES = ("reading", "retrieval", "answer", "reopen")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def catalog_models(catalog):
    return {row["presetId"]: row for row in catalog["models"]}


def changed_presets(previous, current):
    def routes(catalog):
        providers = {row["providerId"]: row for row in catalog["providers"]}
        exceptions = {row["id"]: row for row in catalog["exceptions"]}
        result = {}
        for preset, model in catalog_models(catalog).items():
            provider = providers[model["providerId"]]
            result[preset] = (
                {key: value for key, value in model.items() if key not in {"displayName", "selection"}},
                {key: value for key, value in provider.items() if key not in {"defaultPresetId", "contract"}},
                [{key: value for key, value in exceptions[identity].items() if key not in {"appliesTo", "contract"}}
                 for identity in sorted(model.get("exceptionIds", []))],
            )
        return result

    old = routes(previous)
    return {preset for preset, route in routes(current).items() if old.get(preset) != route}


def checked_file(root, record, name):
    path = safe_relative_file(root, record["path"], name)
    require(sha256_file(path) == record["sha256"], f"{name}: file hash mismatch")
    return path


def count(value, name):
    require(type(value) is int and value >= 0, f"{name}: expected non-negative integer")
    return value


def verify_run(root, run, model, built_at):
    require((run["provider"], run["model"]) == (model["providerId"], model["modelId"]), "wrong selected route")
    require(run["attempt"] and run["submissions"] == 1, "missing attempt or more than one submission")
    submitted = parse_utc(run["submitted_at"], "submitted_at")
    require(submitted >= built_at, "attempt predates candidate")
    budget = run["preflight"]
    require(parse_utc(budget["checked_at"], "preflight.checked_at") <= submitted, "preflight recorded after submit")
    estimated = count(budget["estimated_cny_micros"], "preflight cost")
    require(estimated > 0 and bool(budget["basis"].strip()), "missing paid preflight")
    if estimated > 3_000_000:
        require(count(budget.get("approved_cny_micros"), "approved budget") >= estimated
                and bool(budget.get("approval_reference", "").strip()), "paid preflight needs approval")

    reading, retrieval, answer, reopen = (run[stage] for stage in STAGES)
    for name, stage in zip(STAGES, (reading, retrieval, answer, reopen)):
        require(stage["status"] == "PASS", f"{name}: {stage['status']}")
        checked_file(root, stage["evidence"], name)
    for name, stage in zip(STAGES[:3], (reading, retrieval, answer)):
        calls = stage["calls"]
        require(isinstance(calls, list), f"{name}: missing call ledger")
        require(bool(calls) or (name == "reading" and stage["mode"] == "LOCAL"), f"{name}: missing physical call")
        for call in calls:
            count(call["amount_micros"], f"{name} cost")
            require(call["basis"] in {"PROVIDER_REPORTED", "LOCAL_ESTIMATE", "APP_LEDGER_DISPLAY"}
                    and call["currency"] in {"CNY", "USD"}, f"{name}: unknown cost or currency")
    require(reading["mode"] in {"LOCAL", "REMOTE"} and (reading["mode"] == "LOCAL") == (not reading["calls"]), "reading mode and call ledger disagree")

    sources = retrieval["structured_sources"]
    require(isinstance(sources, list) and sources and all(urlsplit(url).scheme == "https" and urlsplit(url).hostname
            and not urlsplit(url).username for url in sources), "retrieval: missing structured HTTPS sources")
    require(count(retrieval["planned"], "retrieval scope") > 0 and retrieval["covered"] == retrieval["planned"],
            "retrieval: incomplete scope")
    require(len(answer["calls"]) == 1 and answer["returned_model"] == run["model"] and answer["text"].strip(),
            "answer: missing complete original-model answer")

    attachments = run["synthetic_files"]
    require(isinstance(attachments, list) and attachments, "missing public synthetic file")
    all_markers = set()
    for attachment in attachments:
        require(attachment["public_synthetic"] is True, "attachment is not marked public synthetic")
        source = checked_file(root, attachment, "synthetic attachment")
        markers = attachment["markers"]
        require(isinstance(markers, list) and len(markers) >= 2 and len(set(markers)) == len(markers), "missing distinct file markers")
        for marker in markers:
            require(isinstance(marker, str) and marker.strip() and marker not in all_markers
                    and marker not in run["prompt"] and marker in answer["text"], "file marker missing, repeated or present in prompt")
            all_markers.add(marker)
        if source.suffix.lower() in {".md", ".txt"}:
            material = source.read_text(encoding="utf-8")
            positions = [material.find(marker) for marker in markers]
            require(min(positions) >= 0 and positions == sorted(positions), "synthetic text has missing or reordered markers")

    require(reopen["attempt"] == run["attempt"] and reopen["same_file_answer_and_sources"] is True,
            "reopen: changed attempt or missing data")
    require(parse_utc(reopen["at"], "reopen.at") > submitted, "reopen: invalid evidence time")
    require(count(reopen["calls_before"], "pre-reopen calls") == count(reopen["calls_after"], "post-reopen calls")
            and reopen["calls_before"] >= len(retrieval["calls"]) + 1, "reopen: call ledger changed or missing")


def verify(receipt_path, candidate, platform, models, required):
    receipt = read_json(receipt_path)
    require(receipt["schema_version"] == 1 and receipt["evidence_kind"] == "INSTALLED_RELEASE_LIVE", "wrong evidence kind")
    require(receipt["platform"] == platform, "wrong device platform")
    require(receipt["device"].strip() and receipt["os"].strip(), "missing device or OS")
    candidate_hash = sha256_file(candidate)
    require(receipt["candidate_sha256"] == receipt["installed_package_sha256"] == candidate_hash, "wrong installed candidate")
    built_at = parse_utc(receipt["built_at"], "built_at")
    runs = {run["preset"]: run for run in receipt["runs"]}
    require(len(runs) == len(receipt["runs"]) and set(runs) == required, "receipt scope must match requested presets")
    for preset, run in runs.items():
        try:
            verify_run(receipt_path.parent, run, models[preset], built_at)
        except (KeyError, TypeError, AttributeError, ValueError) as error:
            raise ValueError(f"{preset}: {error}") from error


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--platform", choices=("android", "macos", "windows"), required=True)
    parser.add_argument("--candidate", type=Path, required=True)
    parser.add_argument("--receipt", type=Path)
    parser.add_argument("--preset", action="append", default=[])
    parser.add_argument("--baseline-catalog", type=Path, help="frozen catalog from the previously accepted candidate")
    args = parser.parse_args()
    catalog = read_json(CATALOG)
    models = catalog_models(catalog)
    required = set(args.preset)
    require(len(required) == len(args.preset) and required <= models.keys(), "duplicate or unknown preset")
    require(required or args.baseline_catalog, "explicit preset or baseline catalog is required")
    if args.baseline_catalog:
        required |= changed_presets(read_json(args.baseline_catalog), catalog)
    if not required:
        print("model upgrade acceptance not applicable: no catalog route changed")
        return 0
    require(args.receipt, f"missing live receipt for {', '.join(sorted(required))}")
    verify(args.receipt.resolve(), args.candidate, args.platform, models, required)
    print(f"model upgrade acceptance verified ({args.platform}): {', '.join(sorted(required))}")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, KeyError, TypeError, AttributeError) as error:
        print(f"model upgrade acceptance rejected: {error}", file=sys.stderr)
        raise SystemExit(1)
