#!/usr/bin/env python3
"""Check the deployment order and failure recovery without a running Docker daemon."""

import os
from pathlib import Path
import subprocess
import tempfile
from textwrap import dedent
import unittest


DEPLOY = Path(__file__).resolve().parents[1] / "deploy-pi-app.sh"
FUNCTIONS = DEPLOY.read_text().split('\nexec 9>"$LOCK"\n')[0]
WORKFLOW = DEPLOY.parents[1] / ".github/workflows/deploy-main.yml"
OLD_ENV = b"IMAGE=ghcr.io/triplesweb/triplesweb:old\n"
PREFLIGHT = dedent(WORKFLOW.read_text().split('DECISION="$(ssh pi env ', 1)[1]
                   .split("bash -s <<'EOF'\n", 1)[1].split("          EOF\n", 1)[0])

SETUP = r'''
source ./functions.sh
touch docker-compose.yml
printf '%s\n' "$PREVIOUS_TREE" > .deploy-migration-tree

docker() {
  echo "docker:$*" >> calls
  if [[ "$1 $2" == 'compose -f' ]]; then
    shift 3
    case "$*" in
      'config --quiet') ;;
      'ps -q mariadb') echo db-id ;;
      'ps -q app')
        if [[ -f restored ]]; then echo restored-id
        elif [[ -f candidate ]]; then echo new-id
        else echo old-id
        fi ;;
      'pull app') [[ "$FAILURE" != pull ]] ;;
      'up -d --no-deps --force-recreate app') touch candidate ;;
      'up -d --no-deps app') echo "restored:$IMAGE" >> calls; touch restored ;;
      'stop -t 600 app'|'stop -t 10 app'|'logs --tail=120 app') ;;
      *) return 77 ;;
    esac
  elif [[ "$1" == inspect ]]; then
    case "$3" in
      *Health.Status*) echo healthy ;;
      *Config.Image*) [[ "$4" == new-id ]] && echo "$IMAGE" || echo "$RUNNING_IMAGE" ;;
      *Config.Env*)
        if [[ "$4" == restored-id ]]; then
          printf '%s\n' "OBJEKT_MINT_CHAIN_ENABLED=$RESTORED_CHAIN_ENABLED" "OBJEKT_MINT_CHAIN_ID=$RESTORED_CHAIN_ID" "FLYWAY_ENABLED=$RESTORED_FLYWAY_ENABLED"
        elif [[ "$4" == new-id ]]; then
          printf '%s\n' 'OBJEKT_MINT_CHAIN_ENABLED=true' 'OBJEKT_MINT_CHAIN_ID=8453' 'FLYWAY_ENABLED=true'
          if [[ "${NEW_ALCHEMY_API_KEY_PRESENT:-1}" == 1 ]]; then
            printf 'ALCHEMY_API_KEY=%s\n' "${NEW_ALCHEMY_API_KEY:-}"
          fi
        else
          printf '%s\n' "OBJEKT_MINT_CHAIN_ENABLED=$CHAIN_ENABLED" "OBJEKT_MINT_CHAIN_ID=$CHAIN_ID" "FLYWAY_ENABLED=$FLYWAY_ENABLED"
        fi ;;
    esac
  elif [[ "$1 $2" == 'image inspect' ]]; then
    return 1
  else
    return 77
  fi
}

sleep() { SECONDS=$((SECONDS + $1)); }
curl() {
  case "${*: -1}" in
    */actuator/health/readiness)
      echo 'probe' >> calls
      [[ "$FAILURE" != readiness || ! -f candidate || -f restored ]] ;;
    */cosmo/objekt/pulse|*/cosmo/objekts/pulse)
      echo 'pulse' >> calls
      if [[ -f candidate && ! -f restored ]]; then
        case "$FAILURE" in
          chain) printf '%s' '{"chainMints":false}'; return ;;
          chain_string) printf '%s' '{"chainMints":"true"}'; return ;;
        esac
      fi
      printf '%s' '{"chainMints":true}' ;;
    */) printf '%s' '200' ;;
  esac
}
cleanup_after_deploy() { echo "cleanup:$1" >> calls; }
run_deploy
'''

PREFLIGHT_SETUP = r'''
docker() {
  if [[ "$1" == compose ]]; then
    echo app-id
  elif [[ "$1 $2" == 'inspect -f' ]]; then
    case "$3" in
      *Config.Image*) echo "$WANT_IMAGE" ;;
      *Config.Env*)
        [[ "$3" == *OBJEKT_MINT_CHAIN_ENABLED* && "$3" == *OBJEKT_MINT_CHAIN_ID* && "$3" == *FLYWAY_ENABLED* ]] || return 91
        [[ -z "$CHAIN_ENABLED" ]] || echo "OBJEKT_MINT_CHAIN_ENABLED=$CHAIN_ENABLED"
        [[ -z "$CHAIN_ID" ]] || echo "OBJEKT_MINT_CHAIN_ID=$CHAIN_ID"
        [[ -z "$FLYWAY_ENABLED" ]] || echo "FLYWAY_ENABLED=$FLYWAY_ENABLED" ;;
      *) return 92 ;;
    esac
  else
    return 93
  fi
}
curl() {
  if [[ "${*: -1}" == */cosmo/objekts/pulse ]]; then
    printf '{"chainMints":%s}' "$PULSE"
  else
    printf '%s' 200
  fi
}
'''


class DeploymentBehaviorTests(unittest.TestCase):
    def run_deploy(self, previous_tree="tree", failure="none", same_image=False,
                   chain_enabled="true", chain_id="8453", flyway_enabled="true",
                   restored_chain="true", restored_chain_id="8453", restored_flyway="true",
                   settings=OLD_ENV, deployment_env=None,
                   new_alchemy_key="configured-test-key", new_alchemy_key_present=True,
                   extra_setup=""):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            dotenv = root / ".env"
            dotenv.write_bytes(settings)
            dotenv.chmod(0o640)
            original_mode = dotenv.stat().st_mode
            (root / "functions.sh").write_text(FUNCTIONS)
            helper = DEPLOY.with_name("deploy-pi-image-retention.sh")
            (root / helper.name).write_text(helper.read_text())
            script = SETUP.replace("run_deploy\n", extra_setup + "\nrun_deploy\n") if extra_setup else SETUP
            (root / "run.sh").write_text(script)
            env = {**os.environ, "IMAGE": "ghcr.io/triplesweb/triplesweb:new", "APP_PORT": "8090",
                   "MIGRATIONS_TREE": "tree", "PREVIOUS_TREE": previous_tree,
                   "FAILURE": failure, "APP_READY_TIMEOUT_SECONDS": "1",
                   "RUNNING_IMAGE": "ghcr.io/triplesweb/triplesweb:" + ("new" if same_image else "old"),
                   "CHAIN_ENABLED": chain_enabled, "CHAIN_ID": chain_id, "FLYWAY_ENABLED": flyway_enabled,
                   "RESTORED_CHAIN_ENABLED": restored_chain, "RESTORED_CHAIN_ID": restored_chain_id,
                   "RESTORED_FLYWAY_ENABLED": restored_flyway,
                   "NEW_ALCHEMY_API_KEY": new_alchemy_key,
                   "NEW_ALCHEMY_API_KEY_PRESENT": "1" if new_alchemy_key_present else "0"}
            env.update(deployment_env or {})
            result = subprocess.run(["bash", "run.sh"], cwd=root, env=env,
                                    capture_output=True, text=True, timeout=10)
            self.assertEqual(dotenv.stat().st_mode, original_mode)
            self.assertEqual(list(root.glob(".env.deploy.*")), [])
            return result, (root / "calls").read_text(), dotenv.read_bytes()

    def assert_order(self, calls, *events):
        offsets = [calls.index(event) for event in events]
        self.assertEqual(offsets, sorted(offsets), calls)

    def test_single_app_deploy_stops_old_app_before_start(self):
        result, calls, settings = self.run_deploy()
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assert_order(calls, "pull app", "stop -t 600 app",
                          "up -d --no-deps --force-recreate app", "probe", "pulse")
        self.assertNotIn("docker:ps -aq", calls)
        self.assertEqual(settings, b"IMAGE=ghcr.io/triplesweb/triplesweb:new\nFLYWAY_ENABLED=true\n")

    def test_success_persists_only_supplied_settings_and_preserves_other_lines(self):
        original = (
            b"IMAGE=old\r\n"
            b"OBJEKT_MINT_CHAIN_ENABLED=false\r\n"
            b"OBJEKT_MINT_CHAIN_ENABLED=duplicate\r\n"
            b"# comment with $dollar and 'quotes'\r\n"
            b"MYSQL_PASSWORD='secret # value$1'\r\n"
            b"OBJEKT_MINT_RPC_URL=https://old.invalid\r\n"
            b"OBJEKT_MINT_CONTRACT=keep\r\n"
            b"OTHER_SECRET=last"
        )
        result, _, settings = self.run_deploy(settings=original, deployment_env={
            "OBJEKT_MINT_CHAIN_ENABLED": "true",
            "OBJEKT_MINT_CHAIN_ID": "8453",
            "OBJEKT_MINT_RPC_URL": "https://rpc.invalid/private-token",
            "OBJEKT_MINT_AUDIT_ENABLED": "true",
            "OBJEKT_TRANSFERS_BASE_ENABLED": "",
        })
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertEqual(settings, (
            b"# comment with $dollar and 'quotes'\r\n"
            b"MYSQL_PASSWORD='secret # value$1'\r\n"
            b"OBJEKT_MINT_CONTRACT=keep\r\n"
            b"OTHER_SECRET=last\r\n"
            b"IMAGE=ghcr.io/triplesweb/triplesweb:new\r\n"
            b"OBJEKT_MINT_CHAIN_ENABLED=true\r\n"
            b"OBJEKT_MINT_CHAIN_ID=8453\r\n"
            b"OBJEKT_MINT_RPC_URL=https://rpc.invalid/private-token\r\n"
            b"OBJEKT_MINT_AUDIT_ENABLED=true\r\n"
            b"FLYWAY_ENABLED=true\r\n"
        ))
        self.assertNotIn("private-token", result.stdout + result.stderr)
        self.assertNotIn("secret # value", result.stdout + result.stderr)

    def test_invalid_target_value_warns_only_key_and_keeps_existing_line(self):
        original = b"IMAGE=old\nOBJEKT_MINT_RPC_URL=https://keep.invalid\nSECRET=keep\n"
        bad_value = "https://bad.invalid/secret token\nINJECTED=1"
        result, _, settings = self.run_deploy(settings=original, deployment_env={
            "OBJEKT_MINT_RPC_URL": bad_value,
            "OBJEKT_MINT_AUDIT_ENABLED": "true",
        })
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("::warning::", result.stdout)
        self.assertIn("OBJEKT_MINT_RPC_URL", result.stdout)
        self.assertNotIn("secret token", result.stdout + result.stderr)
        self.assertNotIn("INJECTED", result.stdout + result.stderr)
        self.assertEqual(settings, (
            b"OBJEKT_MINT_RPC_URL=https://keep.invalid\n"
            b"SECRET=keep\n"
            b"IMAGE=ghcr.io/triplesweb/triplesweb:new\n"
            b"OBJEKT_MINT_AUDIT_ENABLED=true\n"
            b"FLYWAY_ENABLED=true\n"
        ))

    def test_empty_env_skips_replace_with_warning_and_succeeds(self):
        for empty in [b"", b"\n"]:
            with self.subTest(empty=empty):
                result, _, settings = self.run_deploy(settings=empty)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertIn("::warning::", result.stdout)
                self.assertEqual(settings, empty)

    def test_non_target_line_change_blocks_replace_with_warning_and_succeeds(self):
        original = b"IMAGE=old\nMYSQL_PASSWORD=top-secret\n"
        tamper = r'''
stage_runtime_env() {
  printf 'MYSQL_PASSWORD=corrupted\nIMAGE=%s\nFLYWAY_ENABLED=%s\n' "$IMAGE" "$FLYWAY_ENABLED" > "$2"
}
'''
        result, _, settings = self.run_deploy(settings=original, extra_setup=tamper)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("::warning::", result.stdout)
        self.assertEqual(settings, original)

    def test_alchemy_api_key_warning_triggers_only_when_empty_and_never_prints_value(self):
        for label, present, value, expect_warn in [
            ("empty", True, "", True),
            ("spaces", True, "   ", True),
            ("absent", False, "", True),
            ("configured", True, "alchemy-super-secret-value", False),
        ]:
            with self.subTest(case=label):
                result, _, _ = self.run_deploy(new_alchemy_key=value, new_alchemy_key_present=present)
                self.assertEqual(result.returncode, 0, result.stderr)
                combined = result.stdout + result.stderr
                self.assertNotIn("alchemy-super-secret-value", combined)
                if expect_warn:
                    self.assertIn("::warning::", result.stdout)
                    self.assertIn("ALCHEMY_API_KEY", result.stdout)
                else:
                    self.assertNotIn("ALCHEMY_API_KEY", combined)

    def test_pull_failure_keeps_the_existing_site_running(self):
        result, calls, settings = self.run_deploy(failure="pull")
        self.assertNotEqual(result.returncode, 0)
        self.assertEqual(calls.count("pull app"), 5)
        self.assertNotIn("stop ", calls)
        self.assertEqual(settings, OLD_ENV)

    def test_single_app_rollback_uses_the_previous_image_when_db_is_unchanged(self):
        original = OLD_ENV + b"OBJEKT_MINT_AUDIT_ENABLED=false\r\nSECRET=no-final-newline"
        result, calls, settings = self.run_deploy(
            failure="readiness", settings=original, deployment_env={"OBJEKT_MINT_AUDIT_ENABLED": "true"}
        )
        self.assertNotEqual(result.returncode, 0)
        self.assert_order(calls, "stop -t 600 app", "probe", "stop -t 10 app",
                          "restored:ghcr.io/triplesweb/triplesweb:old")
        self.assertIn("previous app is serving again", result.stderr)
        self.assertEqual(settings, original)

    def test_changed_migrations_run_after_stop_and_disable_automatic_image_rollback(self):
        result, calls, _ = self.run_deploy(previous_tree="older-tree", failure="readiness")
        self.assertNotEqual(result.returncode, 0)
        self.assert_order(calls, "pull app", "stop -t 600 app", "up -d --no-deps --force-recreate app",
                          "probe", "stop -t 10 app")
        self.assertNotIn("restored:", calls)
        self.assertIn("No healthy rollback", result.stderr)

    def test_workflow_skips_only_when_flags_and_pulse_are_true(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / ".dev-retired").touch()
            (root / ".env").write_text("APP_PORT=8090\n")
            (root / ".deploy-migration-tree").write_text("tree\n")
            for chain, chain_id, flyway, pulse, expected in [
                ("true", "8453", "true", "true", "skip=true"), ("false", "8453", "true", "true", "skip=false"),
                ("true", "2741", "true", "true", "skip=false"), ("true", "", "true", "true", "skip=false"),
                ("true", "8453", "false", "true", "skip=false"), ("", "8453", "true", "true", "skip=false"),
                ("true", "8453", "", "true", "skip=false"), ("true", "8453", "true", "false", "skip=false"),
                ("true", "8453", "true", '"true"', "skip=false"),
            ]:
                with self.subTest(chain=chain, chain_id=chain_id, flyway=flyway, pulse=pulse):
                    env = {**os.environ, "PI_DEPLOY_PATH": str(root), "WANT_IMAGE": "image:sha",
                           "MIGRATIONS_TREE": "tree", "CHAIN_ENABLED": chain, "CHAIN_ID": chain_id,
                           "FLYWAY_ENABLED": flyway, "PULSE": pulse}
                    result = subprocess.run(["bash", "-s"], input=PREFLIGHT_SETUP + PREFLIGHT, env=env,
                                            capture_output=True, text=True, timeout=10)
                    self.assertEqual(result.returncode, 0, result.stderr)
                    self.assertEqual(result.stdout.strip(), expected)

    def test_rollback_requires_both_flags_even_if_the_restored_pulse_would_be_true(self):
        for chain, flyway in [("false", "true"), ("true", "false")]:
            with self.subTest(chain=chain, flyway=flyway):
                result, calls, _ = self.run_deploy(failure="readiness", restored_chain=chain, restored_flyway=flyway)
                self.assertNotEqual(result.returncode, 0)
                self.assertRegex(calls, r'(?m)^docker:inspect .*Config.Env.* restored-id$')
                self.assertNotIn("pulse", calls)
                self.assertIn("No healthy rollback", result.stderr)

    def test_locked_deploy_recreates_same_image_when_a_running_flag_is_false(self):
        for chain, flyway in [("false", "true"), ("true", "false")]:
            with self.subTest(chain=chain, flyway=flyway):
                result, calls, _ = self.run_deploy(same_image=True, chain_enabled=chain, flyway_enabled=flyway)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assert_order(calls, "stop -t 600 app", "up -d --no-deps --force-recreate app", "pulse")

    def test_locked_deploy_skips_a_verified_chain_enabled_container(self):
        result, calls, _ = self.run_deploy(same_image=True)
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("pulse", calls)
        self.assertNotIn("--force-recreate", calls)

    def test_successful_readiness_is_insufficient_without_a_boolean_chain_pulse(self):
        for failure in ["chain", "chain_string"]:
            with self.subTest(failure=failure):
                result, calls, settings = self.run_deploy(failure=failure)
                self.assertNotEqual(result.returncode, 0)
                self.assert_order(calls, "probe", "pulse", "stop -t 10 app",
                                  "restored:ghcr.io/triplesweb/triplesweb:old")
                self.assertEqual(settings, OLD_ENV)


if __name__ == "__main__":
    unittest.main()
