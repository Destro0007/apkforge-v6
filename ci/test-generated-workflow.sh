#!/bin/bash
# Executes the *generated* workflow's own steps (extracted from the YAML the app produced)
# so the app's real cloud-build path is exercised, not just a hand-written gradle call.
set -e
cd exported/hello_world
python3 - <<'PY'
import yaml, json
w = yaml.safe_load(open('.github/workflows/build.yml'))
assert 'workflow_dispatch' in (w.get('on') or w.get(True)), "workflow_dispatch missing"
steps = {s.get('name'): s for s in w['jobs']['build']['steps']}
json.dump({k: v.get('run') for k, v in steps.items() if v.get('run')}, open('/tmp/gen-steps.json', 'w'))
print("generated workflow steps:", list(steps))
PY
git init -q . && git config user.email ci@test && git config user.name ci
export GITHUB_OUTPUT=/tmp/gh_out GITHUB_STEP_SUMMARY=/tmp/gh_sum; : > $GITHUB_OUTPUT; : > $GITHUB_STEP_SUMMARY
export KEYSTORE_PASSWORD=apkforge_store KEY_ALIAS=apkforge KEY_PASSWORD=apkforge_store
run_step() { python3 -c "import json,sys;print(json.load(open('/tmp/gen-steps.json'))[sys.argv[1]])" "$1" > /tmp/step.sh; bash -e /tmp/step.sh; }
echo "== generated step: Setup signing keystore"; run_step "Setup signing keystore"
test -f signing/release.keystore
echo "== generated step: Build APK (debug)"; run_step "Build APK"
test -f app/build/outputs/apk/debug/app-debug.apk
echo "== release build with the generated signing config"
gradle assembleRelease --console=plain -q
test -f app/build/outputs/apk/release/app-release.apk
echo "GENERATED WORKFLOW OK"
