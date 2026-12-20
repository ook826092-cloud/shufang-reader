#!/usr/bin/env bash
# 仓库基线与合规检查脚本（本地与 CI 共用）
# 轻量、快速、无外部依赖（仅 bash + git + python3）。
set -euo pipefail

cd "$(git rev-parse --show-toplevel 2>/dev/null || pwd)"

fail=0
ok()   { printf '  OK   %s\n' "$*"; }
err()  { printf '::error::%s\n' "$*" >&2; fail=1; }

echo "== 1. 许可与合规文件存在性校验 =="
REQUIRED_FILES=(
  "LICENSE"
  "NOTICE"
  "NOTICE.txt"
  "UPSTREAM.md"
  "SHUFANG_MODIFICATIONS.md"
  "README.md"
  "docs/README.md"
  "docs/随身书房_Android_完整开发文档_v1.0.md"
  "docs/随身书房_Android_开发文档_资料索引.md"
  "docs/iOS_顶级阅读器_UI_设计与_Compose_落地档案.md"
  "docs/Android_Markdown_渲染方案对比调研_2026.md"
)
for f in "${REQUIRED_FILES[@]}"; do
  if [ -s "$f" ]; then
    ok "$f"
  else
    err "缺少或为空：$f"
  fi
done

if [ -d docs ] && [ -n "$(find docs -type f -print -quit)" ]; then
  ok "docs/ 目录存在且非空"
else
  err "docs/ 目录不存在或为空"
fi

echo "== 2. Apache-2.0 基线与来源记录校验 =="
grep -q "Apache License" LICENSE && grep -q "Version 2.0" LICENSE \
  && ok "LICENSE 为 Apache License 2.0 文本" \
  || err "LICENSE 未包含 Apache License 2.0 标识"

grep -q "Lumi Books" NOTICE && grep -q "Huangder" NOTICE \
  && ok "NOTICE 保留上游版权与归属声明" \
  || err "NOTICE 缺少上游 Lumi Books / Huangder 归属声明"

grep -q "libmobi" NOTICE.txt \
  && ok "NOTICE.txt 保留上游附加声明" \
  || err "NOTICE.txt 缺少上游 libmobi 等声明"

grep -q "https://github.com/huangder/Lumi_Books" UPSTREAM.md \
  && grep -q "b9f734a9fd0b0497320144f2b961c2a0efa3fe5d" UPSTREAM.md \
  && ok "UPSTREAM.md 记录上游仓库 URL 与基线 commit SHA" \
  || err "UPSTREAM.md 缺少上游仓库 URL 或基线 commit SHA"

echo "== 3. CI/CD 门禁结构校验（死线规则） =="
if [ -s .github/workflows/ci.yml ]; then
  ok ".github/workflows/ci.yml 存在"
else
  err "缺少 .github/workflows/ci.yml"
fi
if [ -s .github/workflows/release.yml ]; then
  ok ".github/workflows/release.yml 存在"
  grep -q "needs: static-checks" .github/workflows/release.yml \
    && ok "release.yml 的 APK 编译 job 通过 needs: static-checks 强依赖静态检查门禁" \
    || err "release.yml 缺少 needs: static-checks 强依赖"
  grep -q "./.github/workflows/ci.yml" .github/workflows/release.yml \
    && ok "release.yml 复用 ci.yml 作为静态检查门禁" \
    || err "release.yml 未复用 ci.yml 门禁"
  grep -q "assembleRelease" .github/workflows/release.yml \
    && ok "release.yml 只声明 assembleRelease" \
    || err "release.yml 未声明 assembleRelease"
  if grep -qE "assembleDebug|testDebugUnitTest" .github/workflows/*.yml; then
    err "工作流中出现 debug APK 构建任务（违反只编译 release APK 规则）"
  else
    ok "工作流中无 debug APK 构建任务"
  fi
else
  err "缺少 .github/workflows/release.yml"
fi

echo "== 4. 禁止入库的签名文件校验 =="
FORBIDDEN=$(git ls-files | grep -E '(\.jks$|\.keystore$|\.p12$|(^|/)签名说明\.txt$|(^|/)keystore\.properties$)' || true)
if [ -n "$FORBIDDEN" ]; then
  while IFS= read -r f; do err "禁止入库的签名/密钥文件被跟踪：$f"; done <<< "$FORBIDDEN"
else
  ok "未跟踪任何签名文件（*.jks / *.keystore / *.p12 / 签名说明.txt / keystore.properties）"
fi

echo "== 5. 常见密钥泄露模式扫描（命中时只报告位置，不打印内容） =="
python3 - <<'PY'
import os, re, subprocess, sys

try:
    out = subprocess.check_output(["git", "ls-files", "-z"])
    files = [p for p in out.decode("utf-8", "surrogateescape").split("\0") if p]
except Exception:
    files = []

patterns = [
    ("github_token_classic", re.compile(r"gh[pousr]_[A-Za-z0-9]{36,}")),
    ("github_token_fine_grained", re.compile(r"github_pat_[A-Za-z0-9_]{20,}")),
    ("aws_access_key_id", re.compile(r"AKIA[0-9A-Z]{16}")),
    ("private_key_block", re.compile(r"-----BEGIN (?:RSA |EC |DSA |OPENSSH |PGP )?PRIVATE KEY-----")),
    ("slack_token", re.compile(r"xox[baprs]-[A-Za-z0-9-]{10,}")),
    ("google_api_key", re.compile(r"AIza[0-9A-Za-z_\-]{35}")),
]

SKIP_PREFIXES = (".github/", ".git/")
hits = []
scanned = 0
for path in files:
    if path.startswith(SKIP_PREFIXES) or not os.path.isfile(path):
        continue
    try:
        with open(path, "rb") as fh:
            data = fh.read()
    except OSError:
        continue
    if b"\x00" in data[:8000]:
        continue
    scanned += 1
    text = data.decode("utf-8", "ignore")
    for lineno, line in enumerate(text.splitlines(), 1):
        for label, rx in patterns:
            if rx.search(line):
                hits.append((label, path, lineno))

if hits:
    for label, path, lineno in hits:
        print(f"::error::疑似密钥泄露模式 {label} 命中 {path}:{lineno}（内容已隐藏）", file=sys.stderr)
    sys.exit(1)
print(f"  OK   已扫描 {scanned} 个文本文件，未发现常见密钥泄露模式")
PY

if [ "$fail" -ne 0 ]; then
  echo "基线检查失败。" >&2
  exit 1
fi
echo "基线检查全部通过。"
