#!/usr/bin/env python3
"""判定本次 CI 是否需要跑重型门禁（编译 / Lint / Detekt / 4 分片单测 / CodeQL）。

规则（宁严勿漏）：
    - 仅当本次变更全部属于「非代码文件」时才返回 code_changed=false：
        * 任意位置的 Markdown（*.md）、docs/、devdocs/、LICENSE / NOTICE 等纯文档/声明；
        * .github/** （workflow、CI 脚本、模板）；
        * assets/ 或 */assets/ 下的非代码资源（图片 / 字体 / SVG / HTML / JSON / TXT 等）。
          注意：assets 里的 *.js / *.ts / *.cjs / *.mjs 等仍视为代码（会触发完整 CI + CodeQL）。
    - 其余一切文件（Kotlin/Java/JS/TS、资源 XML、Gradle 构建脚本、gradle.properties、
      third_party、config、tests、tools 等）都视为代码改动 → code_changed=true，完整硬门禁原样执行。
    - release.yml workflow_call(force_full=true)、workflow_dispatch、初始 push、API 失败/列表截断
      一律保守返回 code_changed=true（绝不因判定失败悄悄跳过门禁）。

输出到 $GITHUB_OUTPUT：
    code_changed=true|false
    reason=<一句话原因>

本地自测：
    printf 'README.md\n.github/workflows/ci.yml\napp/src/main/assets/icon.png\n' | \
        python3 .github/scripts/classify-changes.py --classify-list
"""
from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request

LIGHT_PREFIXES = (".github/", "docs/", "devdocs/")
ALWAYS_LIGHT_FILES = {
    "license",
    "notice",
    "notice.txt",
    ".gitignore",
    ".gitattributes",
    ".editorconfig",
    "upstream.md",
    "shufang_modifications.md",
    "readme.md",
    "changelog.md",
}
# 即使位于 assets/ 目录下也必须视为代码的扩展名
CODE_EXTS = {
    ".kt",
    ".kts",
    ".java",
    ".gradle",
    ".js",
    ".ts",
    ".tsx",
    ".jsx",
    ".mjs",
    ".cjs",
}


def is_light_file(path: str) -> bool:
    p = path.strip().replace("\\", "/")
    while p.startswith("./"):
        p = p[2:]
    p = p.lstrip("/")
    low = p.lower()
    if not low:
        return True
    if low in ALWAYS_LIGHT_FILES:
        return True
    if low.startswith(LIGHT_PREFIXES):
        return True
    if low.endswith(".md"):
        return True
    ext = os.path.splitext(low)[1]
    if low.startswith("assets/") or "/assets/" in low:
        return ext not in CODE_EXTS
    return False


def classify(files: list[str]) -> tuple[bool, str]:
    code_files = [f for f in files if not is_light_file(f)]
    if not code_files:
        if not files:
            return True, "未获取到变更文件列表，保守按代码改动处理"
        return False, "仅文档 / 工作流 / 非代码资源改动，跳过重型门禁"
    sample = ", ".join(code_files[:5])
    more = "" if len(code_files) <= 5 else f" 等 {len(code_files)} 个"
    return True, f"检测到代码/构建/资源改动：{sample}{more}"


def api_get(path: str, token: str) -> list[dict]:
    req = urllib.request.Request(
        "https://api.github.com" + path,
        headers={
            "Authorization": f"Bearer {token}",
            "Accept": "application/vnd.github+json",
            "User-Agent": "shufang-ci-classify",
        },
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def list_pr_files(repo: str, pr: str, token: str) -> list[str]:
    files: list[str] = []
    page = 1
    while page <= 30:
        data = api_get(f"/repos/{repo}/pulls/{pr}/files?per_page=100&page={page}", token)
        if not data:
            break
        files.extend(item["filename"] for item in data)
        if len(data) < 100:
            break
        page += 1
    else:
        raise RuntimeError("PR 文件超过 3000 个，列表被截断")
    return files


def list_push_files(repo: str, before: str, after: str, token: str) -> list[str]:
    if not before or not after or set(before) == {"0"}:
        raise RuntimeError("push before/after 不完整（初始推送）")
    data = api_get(f"/repos/{repo}/compare/{before}...{after}?per_page=100", token)
    files = [item.get("filename", "") for item in data.get("files", [])]
    if len(files) >= 300:
        raise RuntimeError("compare 文件列表达到 300 条上限，可能被截断")
    return files


def emit(code_changed: bool, reason: str) -> None:
    out = os.environ.get("GITHUB_OUTPUT")
    if out:
        with open(out, "a", encoding="utf-8") as fh:
            fh.write(f"code_changed={'true' if code_changed else 'false'}\n")
            fh.write(f"reason={reason.replace(chr(10), ' ')}\n")
    summary = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary:
        with open(summary, "a", encoding="utf-8") as fh:
            label = "需要完整 CI（重型门禁）" if code_changed else "仅轻量检查（秒绿）"
            fh.write(f"### CI 变更判定：{label}\n\n{reason}\n\n")


def main() -> int:
    if len(sys.argv) > 1 and sys.argv[1] == "--classify-list":
        files = [line.strip() for line in sys.stdin.read().splitlines() if line.strip()]
        code, reason = classify(files)
        print("code_changed=" + ("true" if code else "false"))
        print("reason=" + reason)
        return 0

    event = os.environ.get("EVENT_NAME", "")
    force_full = os.environ.get("FORCE_FULL", "").strip().lower() in ("true", "1", "yes")
    repo = os.environ.get("GITHUB_REPOSITORY", "")
    token = os.environ.get("GH_TOKEN", "")
    pr = os.environ.get("PR_NUMBER", "")
    before = os.environ.get("PUSH_BEFORE", "")
    after = os.environ.get("PUSH_AFTER", "")

    if force_full or event == "workflow_dispatch":
        emit(True, "workflow_call(force_full) 或手动触发：保守执行完整硬门禁")
        print("code_changed=true (force full)")
        return 0

    try:
        if event == "pull_request":
            files = list_pr_files(repo, pr, token)
        elif event == "push":
            files = list_push_files(repo, before, after, token)
        else:
            emit(True, f"未知事件 {event}：保守执行完整硬门禁")
            print(f"code_changed=true (unknown event {event})")
            return 0
        code, reason = classify(files)
        print(f"变更文件 {len(files)} 个 → code_changed={'true' if code else 'false'}：{reason}")
        for path in files[:60]:
            print(f"  - {path}")
        if len(files) > 60:
            print(f"  ... 其余 {len(files) - 60} 个")
        emit(code, reason)
        return 0
    except Exception as exc:  # noqa: BLE001 - 判定失败必须保守走全量门禁
        reason = f"变更判定失败（{type(exc).__name__}: {exc}），保守按代码改动处理"
        print("::warning::" + reason)
        emit(True, reason)
        return 0


if __name__ == "__main__":
    raise SystemExit(main())
