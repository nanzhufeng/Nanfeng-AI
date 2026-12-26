"""The release gate must reject incomplete and stale evidence at its CLI boundary."""

import copy
import hashlib
import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path


SCRIPT = Path(__file__).resolve().parents[1] / "verify_model_upgrade_acceptance.py"
PRESET = "CLAUDE_SONNET_5_6"
MODEL = "anthropic/claude-sonnet-5.6"


class ModelUpgradeAcceptanceTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        package = self.write("candidate.apk", "release candidate")
        attachment = self.write("fixture.txt", "RIME-836Q\nPython 3.14.0\nJADE-519V")
        evidence = self.write("attestation.txt", "Fictional stage evidence for this test only")
        call = {"amount_micros": 123, "currency": "CNY", "basis": "APP_LEDGER_DISPLAY"}
        passed = {"status": "PASS", "evidence": evidence}
        self.run_record = {
            "preset": PRESET, "provider": "OPENROUTER", "model": MODEL, "attempt": "trial-1",
            "submissions": 1, "submitted_at": "2026-12-23T21:00:00+08:00", "prompt": "Verify this file",
            "preflight": {"estimated_cny_micros": 2_000_000, "basis": "Same route prior spend",
                          "checked_at": "2026-12-23T20:59:00+08:00"},
            "synthetic_files": [{**attachment, "public_synthetic": True, "markers": ["RIME-836Q", "JADE-519V"]}],
            "reading": {**passed, "mode": "LOCAL", "calls": []},
            "retrieval": {**passed, "calls": [call], "structured_sources": ["https://python.org/"],
                          "planned": 1, "covered": 1},
            "answer": {**passed, "calls": [call], "returned_model": MODEL, "text": "RIME-836Q and JADE-519V"},
            "reopen": {**passed, "attempt": "trial-1", "at": "2026-12-23T21:02:00+08:00",
                       "same_file_answer_and_sources": True, "calls_before": 2, "calls_after": 2},
        }
        self.receipt = {
            "schema_version": 1, "evidence_kind": "INSTALLED_RELEASE_LIVE", "platform": "android",
            "device": "Fictional device", "os": "Android", "built_at": "2026-12-23T20:00:00+08:00",
            "candidate_sha256": package["sha256"], "installed_package_sha256": package["sha256"],
            "runs": [self.run_record],
        }

    def write(self, filename, content):
        (self.root / filename).write_text(content, encoding="utf-8")
        return {"path": filename, "sha256": hashlib.sha256(content.encode()).hexdigest()}

    def invoke(self, *options):
        receipt = self.root / "receipt.json"
        receipt.write_text(json.dumps(self.receipt), encoding="utf-8")
        return subprocess.run([sys.executable, str(SCRIPT), "--platform", "android",
                               "--candidate", str(self.root / "candidate.apk"), *options],
                              capture_output=True, text=True, check=False)

    def check_receipt(self):
        return self.invoke("--preset", PRESET, "--receipt", str(self.root / "receipt.json"))

    def test_complete_candidate_evidence_passes(self):
        result = self.check_receipt()
        self.assertEqual(result.returncode, 0, result.stderr)

    def test_failed_unmeasured_and_incomplete_stages_stay_red(self):
        original = copy.deepcopy(self.run_record)
        for stage, field, value in (
            ("reading", "status", "NOT_RUN"), ("retrieval", "status", "SCOPE_MISMATCH"),
            ("retrieval", "structured_sources", []), ("retrieval", "covered", 0),
            ("retrieval", "calls", [{"amount_micros": None, "currency": "CNY", "basis": "UNKNOWN"}]),
            ("answer", "returned_model", "a-different-model"), ("answer", "text", "RIME-836Q"),
            ("reopen", "calls_after", 3), ("reopen", "same_file_answer_and_sources", False),
            ("preflight", "estimated_cny_micros", 3_000_001),
        ):
            with self.subTest(stage=stage, field=field):
                self.run_record.clear()
                self.run_record.update(copy.deepcopy(original))
                self.run_record[stage][field] = value
                self.assertEqual(self.check_receipt().returncode, 1)

    def test_stale_package_and_simulated_evidence_cannot_pass(self):
        self.receipt["evidence_kind"] = "REPLAY"
        self.assertIn("wrong evidence kind", self.check_receipt().stderr)
        self.receipt["evidence_kind"] = "INSTALLED_RELEASE_LIVE"
        self.write("candidate.apk", "different candidate")
        self.assertIn("wrong installed candidate", self.check_receipt().stderr)

    def test_changed_catalog_requires_receipt_and_unchanged_catalog_does_not(self):
        catalog_path = SCRIPT.parents[1] / "protocol/model-service/model-service-v1.json"
        unchanged = self.invoke("--baseline-catalog", str(catalog_path))
        self.assertEqual(unchanged.returncode, 0, unchanged.stderr)
        catalog = json.loads(catalog_path.read_text())
        next(row for row in catalog["models"] if row["presetId"] == PRESET)["modelId"] = "older-id"
        baseline = self.root / "baseline.json"
        baseline.write_text(json.dumps(catalog))
        result = self.invoke("--baseline-catalog", str(baseline))
        self.assertEqual(result.returncode, 1)
        self.assertIn(f"missing live receipt for {PRESET}", result.stderr)

    def test_text_only_and_missing_preset_scope_cannot_pass(self):
        self.run_record["synthetic_files"] = []
        self.assertIn("missing public synthetic file", self.check_receipt().stderr)
        self.receipt["runs"] = []
        self.assertIn("receipt scope", self.check_receipt().stderr)
