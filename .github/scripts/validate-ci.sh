#!/usr/bin/env bash
# 轻量语法自检（文档 / 工作流 / assets 改动时也会运行，秒级完成）：
#   1) 所有 workflow YAML 可解析；
#   2) .github/scripts 下 shell 脚本 bash -n 通过、Python 脚本可编译；
#   3) 单测分片脚本 --verify 通过（零重复、零遗漏）。
set -euo pipefail
cd "$(git rev-parse --show-toplevel 2>/dev/null || pwd)"

echo "== 1. Workflow YAML 语法 =="
python3 - <<'PY' || ruby -ryaml -e 'ARGV.each { |f| YAML.load_file(f); puts "  OK   #{f}" }' .github/workflows/*.yml
import glob, sys, yaml
bad = 0
for path in sorted(glob.glob(".github/workflows/*.yml")):
    try:
        with open(path, encoding="utf-8") as fh:
            data = yaml.safe_load(fh)
        if not isinstance(data, dict) or "jobs" not in data:
            raise ValueError("缺少 jobs 字段")
        print(f"  OK   {path}（jobs: {', '.join(data['jobs'].keys())}）")
    except Exception as exc:  # noqa: BLE001
        print(f"::error::YAML 语法不合法 {path}: {exc}", file=sys.stderr)
        bad += 1
if bad:
    sys.exit(1)
PY

echo "== 2. .github/scripts shell / Python 语法 =="
for sh in .github/scripts/*.sh; do
  bash -n "$sh"
  echo "  OK   bash -n $sh"
done
python3 - <<'PY'
import glob, py_compile, sys
bad = 0
for path in sorted(glob.glob(".github/scripts/*.py")):
    try:
        py_compile.compile(path, doraise=True)
        print(f"  OK   py_compile {path}")
    except Exception as exc:  # noqa: BLE001
        print(f"::error::Python 语法错误 {path}: {exc}", file=sys.stderr)
        bad += 1
sys.exit(1 if bad else 0)
PY

echo "== 3. 单测分片脚本自检（零重复、零遗漏） =="
python3 .github/scripts/shard-unit-tests.py --verify --total 4

echo "轻量语法自检全部通过。"
