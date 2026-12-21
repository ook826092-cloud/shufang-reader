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
  "docs/DEVELOPMENT_PLAN.md"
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
  # ci.yml 必须运行真实的 release 静态检查（编译 + Lint）；JVM 单元测试不产出 APK，
  # 上游 Compose/Robolectric 用例依赖 debug 单元测试变体的 ui-test-manifest，故允许 testDebugUnitTest。
  grep -q "compileReleaseKotlin" .github/workflows/ci.yml \
    && ok "ci.yml 运行 :app:compileReleaseKotlin 静态检查" \
    || err "ci.yml 缺少 :app:compileReleaseKotlin 静态检查"
  grep -q "lintRelease" .github/workflows/ci.yml \
    && ok "ci.yml 运行 :app:lintRelease 静态检查" \
    || err "ci.yml 缺少 :app:lintRelease 静态检查"
  grep -q ":app:detekt" .github/workflows/ci.yml \
    && ok "ci.yml 运行 :app:detekt 静态质量门禁" \
    || err "ci.yml 缺少 :app:detekt 静态质量门禁"
  if grep -qE "(assemble|bundle|package|install|connected)Debug([A-Za-z]*Test)?" .github/workflows/*.yml; then
    err "工作流中出现 debug APK 构建/安装任务（违反只编译 release APK 规则）"
  else
    ok "工作流中无 debug APK 构建任务（仅允许不产出 APK 的 JVM 单元测试）"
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

echo "== 6. XML 语法校验（AndroidManifest / res/xml / strings.xml） =="
python3 - <<'PY'
import glob, sys, xml.etree.ElementTree as ET
files = ["app/src/main/AndroidManifest.xml"] + sorted(glob.glob("app/src/main/res/xml/*.xml")) + sorted(glob.glob("app/src/**/strings.xml", recursive=True))
bad = 0
for path in files:
    try:
        ET.parse(path)
    except Exception as exc:
        print(f"::error::XML 语法不合法 {path}: {exc}", file=sys.stderr)
        bad += 1
if bad:
    sys.exit(1)
print(f"  OK   {len(files)} 个 XML 文件（Manifest / res/xml / strings.xml）语法合法")
PY

[ "$fail" -ne 0 ] && exit 1
echo "== 7. 用户可见品牌残留扫描（随身书房 / Shufang Reader） =="
python3 - <<'PY'
import os, re, sys

# 合规/归属保留与上游参考资料白名单（必须如实保留或仅作内部参考）
WHITELIST_FILES = {
    "LICENSE", "NOTICE", "NOTICE.txt", "UPSTREAM.md", "SHUFANG_MODIFICATIONS.md",
    "app/src/main/assets/dictionaries/catalog.json",
}
WHITELIST_PREFIXES = (
    "docs/", "devdocs/", "third_party/", "tools/", ".github/",
    "app/src/test/", "app/src/androidTest/", "app/src/release/generated/",
    "app/src/main/cpp/",
)
# 只扫描用户可见资源与构建标识
TARGETS = [
    "app/build.gradle.kts", "settings.gradle.kts",
    "app/src/main/AndroidManifest.xml",
    "app/src/main/assets/html/privacy.html",
    "app/src/main/assets/html/terms.html",
    "app/src/main/res/raw/replacement_regex_ai_prompt.txt",
] + sorted(__import__("glob").glob("app/src/main/res/values*/strings.xml")) \
  + sorted(__import__("glob").glob("app/src/diagnostic/res/values*/strings.xml"))

BANNED_TEXT = re.compile(r"Lumi_Books|Lumi Books|LumiBooks|\bLUMI\b|\bLumi\b|huangder\.top|huangder0104|qm\.qq\.com|pd\.qq\.com")
BANNED_BUILD_APPLICATION_ID = re.compile(r"applicationId\s*=\s*\"com\.huangder\.lumibooks\"")
hits = []
for path in TARGETS:
    if path in WHITELIST_FILES or path.startswith(WHITELIST_PREFIXES) or not os.path.isfile(path):
        continue
    text = open(path, encoding="utf-8", errors="ignore").read()
    # Apache-2.0 归属声明中允许出现的上游名称（仅限该固定表述）
    text = text.replace("基于 Lumi_Books 的合规二改", "").replace(
        "上游 Lumi_Books：Copyright 2026 Huangder，Apache-2.0 归属保留", ""
    )
    if path.endswith("strings.xml"):
        # 仅检查 string 节点的值，资源 key 中的 lumi 属于内部标识符
        import xml.etree.ElementTree as ET
        root = ET.parse(path).getroot()
        for node in root.iter("string"):
            value = "".join(node.itertext())
            if BANNED_TEXT.search(value):
                hits.append((path, node.attrib.get("name", "?"), value[:80]))
                break
    else:
        if BANNED_TEXT.search(text) or BANNED_BUILD_APPLICATION_ID.search(text):
            hits.append((path, "-", "brand/upstream residue"))
if hits:
    for path, name, detail in hits:
        print(f"::error::品牌残留 {path} ({name}): {detail}", file=sys.stderr)
    sys.exit(1)
print(f"  OK   已扫描 {len(TARGETS)} 个用户可见资源/构建文件，未发现上游品牌残留")
PY

[ "$fail" -ne 0 ] && exit 1
echo "== 8. 关键品牌口径校验 =="
grep -q 'applicationId = "app.shufang.reader"' app/build.gradle.kts \
  && ok "applicationId = app.shufang.reader" \
  || err "app/build.gradle.kts 缺少 applicationId = app.shufang.reader"

grep -q 'namespace = "app.shufang.reader"' app/build.gradle.kts \
  && ok "namespace = app.shufang.reader" \
  || err "app/build.gradle.kts 缺少 namespace = app.shufang.reader"

grep -q 'com.slack.lint.compose:compose-lint-checks' app/build.gradle.kts \
  && ok "app/build.gradle.kts 已接入 Slack compose-lints" \
  || err "app/build.gradle.kts 缺少 Slack compose-lints lintChecks"

if grep -rqE 'com\.huangder\.lumibooks|com_huangder_lumibooks' app/src/main app/src/test app/src/androidTest app/src/debug app/src/nonDebug app/src/oss app/src/benchmark benchmark app/build.gradle.kts app/proguard-rules.pro 2>/dev/null; then
  err "检测到旧源码包名残留（app.shufang.reader 之前的内部包）"
else
  ok "源码 / 构建脚本 / 清单中旧源码包名零残留"
fi

grep -q '随身书房' app/src/main/res/values/strings.xml \
  && ok "默认 strings.xml 使用「随身书房」品牌" \
  || err "默认 strings.xml 未使用「随身书房」品牌"

echo "== 9. 单语简体中文资源校验（全仓唯一权威 strings.xml） =="
EXTRA_LOCALES="$(find app/src -type d -name 'values-*' ! -name 'values-night' -print 2>/dev/null || true)"
if [ -n "$EXTRA_LOCALES" ]; then
  while IFS= read -r d; do
    [ -n "$d" ] && err "禁止外语资源目录（全仓仅保留默认 values/ 简体中文）：$d"
  done <<< "$EXTRA_LOCALES"
else
  ok "仅保留默认 values/ 简体中文资源（无任何外语 values-* 目录）"
fi
if grep -q 'resourceConfigurations\|resConfigs\|locales_config\|android:localeConfig' app/build.gradle.kts app/src/main/AndroidManifest.xml 2>/dev/null; then
  err "检测到多语言 localeConfig / resourceConfigurations 残留"
else
  ok "未声明多语言 localeConfig / resourceConfigurations（纯默认简体中文回退）"
fi


echo "== 10. 输入法 imePadding 守卫 & 可见历史代号防回归 =="
python3 - <<'PY'
import pathlib, re, sys

# 1) 硬守卫：已知关键输入容器绝不允许丢失 imePadding 适配（一旦回退直接红灯）
HARD_IME_FILES = [
    "app/src/main/java/app/shufang/reader/shufang/feature/editor/MarkdownEditorScreen.kt",
    "app/src/main/java/app/shufang/reader/ui/reader/ReaderSelectionNoteSheet.kt",
]
errors = []
for rel in HARD_IME_FILES:
    p = pathlib.Path(rel)
    if p.exists():
        txt = p.read_text(encoding="utf-8", errors="ignore")
        if re.search(r"\b(BasicTextField|OutlinedTextField|TextField)\s*\(", txt) and "imePadding" not in txt and "imeNestedScroll" not in txt:
            errors.append(f"关键输入文件缺少 imePadding(): {rel}")

# 2) 硬守卫：严禁上游历史代号 Solstice / Filmy / Dream 再出现在品牌标识或更新日志
for rel in [
    "app/src/main/java/app/shufang/reader/ui/components/ShufangWordmark.kt",
    "app/src/main/assets/changelog.md",
]:
    p = pathlib.Path(rel)
    if p.exists():
        txt = p.read_text(encoding="utf-8", errors="ignore")
        if re.search(r"\b(Solstice|Filmy)\b", txt):
            errors.append(f"品牌/更新日志残留上游历史代号: {rel}")

# 3) 软警告：列出其他含 TextField 但未出现 imePadding 的存量 UI 文件（提醒逐个清零，不误伤无关 PR）
soft_hits = []
for p in sorted(pathlib.Path("app/src/main/java").rglob("*.kt")):
    txt = p.read_text(encoding="utf-8", errors="ignore")
    if re.search(r"\b(BasicTextField|OutlinedTextField|TextField)\s*\(", txt):
        if "imePadding" not in txt and "imeNestedScroll" not in txt:
            rel = p.as_posix()
            if rel not in HARD_IME_FILES:
                soft_hits.append(rel)

if errors:
    for e in errors:
        print(f"::error::{e}", file=sys.stderr)
    sys.exit(1)
print(f"  OK   关键输入容器 imePadding 与品牌/更新日志代号守卫通过")
if soft_hits:
    print(f"  WARN 另有 {len(soft_hits)} 个存量文件含 TextField 未显式出现 imePadding（建议后续核查是否由外层容器兜底）")
PY

if [ "$fail" -ne 0 ]; then
  echo "基线检查失败。" >&2
  exit 1
fi
echo "基线检查全部通过。"
