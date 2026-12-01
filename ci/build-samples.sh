#!/bin/bash
# Compiles every project the app generated from its built-in templates.
cd exported || exit 1
PASS=0; FAILN=0; : > ../samples-summary.txt
for d in */; do
  d=${d%/}
  echo "::group::build $d"
  if (cd "$d" && gradle assembleDebug --console=plain -q > ../../sample-$d.log 2>&1); then
    echo "PASS $d" | tee -a ../samples-summary.txt; PASS=$((PASS+1))
  else
    echo "FAIL $d" | tee -a ../samples-summary.txt; FAILN=$((FAILN+1))
    grep -E "^e: |error:|What went wrong" -A2 ../../sample-$d.log | head -15
  fi
  echo "::endgroup::"
done
echo "passed=$PASS failed=$FAILN"
[ "$FAILN" -eq 0 ]
