#!/usr/bin/env python3
"""确定性拆分 JVM 单元测试（:app:testDebugUnitTest）到多个 CI 分片。

为什么用源码扫描而不是 Gradle 通配符：
    1. 本仓库有 610+ 个测试文件、613 个带 @Test 的测试类，其中 33 个文件内还定义
       了辅助类 / Shadow / Fake，只有真正拥有 @Test 的类才能作为 --tests 过滤器；
    2. 少数文件包含多个独立测试类（如 TabMenuTrackerTest.kt 里有 3 个测试类），
       按文件名分片会漏跑同一文件里的其它测试类；
    3. 公开 OSS 基线把 app/src/oss/test 并入 test 源集（premiumEdition=false），
       两处测试源都要扫描；
    4. 一个测试类必须整体落在同一个分片（含 @Config(sdk=[34,35]) 的多 SDK 类），
       否则类级夹具 / 参数组合会被拆散。

分片规则（完全确定性，不依赖文件系统遍历顺序）：
    * 扫描 test / oss/test（存在 premium 源码时按 build.gradle.kts 逻辑切换）下
      所有含 @Test 的 Kotlin 测试类，并提取类的全限定名（嵌套类用 $ 连接）；
    * 估算权重 = @Test 数 × Robolectric SDK 组合数 × (Robolectric 类按 4 倍计)
      + Robolectric 类固定开销 2（主要是 Robolectric 沙箱启动耗时）；
    * 按权重降序（同权重按全限定名升序）贪心放入当前负载最小的分片（LPT）；
    * 覆盖率只由“每个测试类恰好分到一个分片”保证，权重只影响耗时均衡；
      分片算法与权重无关地覆盖全部测试类，零重复、零遗漏。

用法：
    python3 .github/scripts/shard-unit-tests.py --shard 0 --total 4 --output shard0.txt
    python3 .github/scripts/shard-unit-tests.py --verify --total 4
    python3 .github/scripts/shard-unit-tests.py --list --total 4
"""

from __future__ import annotations

import argparse
import pathlib
import re
import sys
from dataclasses import dataclass

# 与 app/build.gradle.kts 的 sourceSets 对齐：
#   test      += (premiumEdition ? src/premium/test : src/oss/test)
#   testDebug += (premiumEdition ? src/premium/debug/test : 无)
# premiumEdition = !forceOss && file("src/premium/java").isDirectory
# 公开 OSS 仓没有 app/src/premium/java，因此当前生效的是 app/src/test + app/src/oss/test。
ROBOLECTRIC_WEIGHT = 4
ROBOLECTRIC_CLASS_OVERHEAD = 2


@dataclass
class TestClass:
    fqcn: str
    source: str
    line: int
    tests: int
    sdk_permutations: int
    robolectric: bool

    @property
    def weight(self) -> int:
        base = self.tests * self.sdk_permutations
        return base * (ROBOLECTRIC_WEIGHT if self.robolectric else 1) + (
            ROBOLECTRIC_CLASS_OVERHEAD if self.robolectric else 0
        )


def test_source_roots(root: pathlib.Path) -> list[pathlib.Path]:
    """Return active JVM unit-test source roots, mirroring app/build.gradle.kts."""
    premium = (root / "app" / "src" / "premium" / "java").is_dir()
    candidates = [
        root / "app" / "src" / "test",
        root / "app" / "src" / "premium" / "test" if premium else root / "app" / "src" / "oss" / "test",
    ]
    if premium:
        candidates.append(root / "app" / "src" / "premium" / "debug" / "test")
    return [p for p in candidates if p.is_dir()]


def clean_kotlin(text: str) -> str:
    """Blank out comments / strings / chars / backtick identifiers, preserving offsets.

    Kotlin string templates ${...} may contain nested strings, chars and braces;
    the state stack tracks those so a raw string whose content ends with a quote
    (written with four consecutive quotes, as in EpubFootnoteAnchorTest.kt)
    terminates correctly.
    """
    out = [" " if ch != "\n" else "\n" for ch in text]
    n = len(text)
    i = 0
    stack: list[list] = [["code", 0]]  # [mode, template_brace_depth]

    def skip_line_comment(pos: int) -> int:
        j = text.find("\n", pos)
        return n if j == -1 else j

    def skip_block_comment(pos: int) -> int:
        depth = 1
        j = pos + 2
        while j < n and depth > 0:
            if text[j : j + 2] == "/*":
                depth += 1
                j += 2
            elif text[j : j + 2] == "*/":
                depth -= 1
                j += 2
            else:
                j += 1
        return j

    def skip_char_literal(pos: int) -> int:
        j = pos + 1
        if j < n and text[j] == "\\":
            j += 2
        else:
            j += 1
        if j < n and text[j] == "'":
            j += 1
        return j

    while i < n:
        mode = stack[-1][0]
        c = text[i]

        if mode in ("code", "template"):
            if text[i : i + 2] == "//":
                i = skip_line_comment(i)
                continue
            if text[i : i + 2] == "/*":
                i = skip_block_comment(i)
                continue
            if text[i : i + 3] == '"""':
                i += 3
                stack.append(["raw", 0])
                continue
            if c == '"':
                i += 1
                stack.append(["string", 0])
                continue
            if c == "'":
                i = skip_char_literal(i)
                continue
            if c == "`":
                j = text.find("`", i + 1)
                i = n if j == -1 else j + 1
                continue
            if mode == "template":
                if c == "{":
                    stack[-1][1] += 1
                    i += 1
                    continue
                if c == "}":
                    if stack[-1][1] == 1:
                        stack.pop()
                    else:
                        stack[-1][1] -= 1
                    i += 1
                    continue
            else:
                out[i] = c
            i += 1
            continue

        if mode == "string":
            if c == "\\":
                i += 2
                continue
            if c == '"':
                stack.pop()
                i += 1
                continue
            if c == "$" and i + 1 < n and text[i + 1] == "{":
                i += 2
                stack.append(["template", 1])
                continue
            i += 1
            continue

        # mode == "raw" (triple-quoted string)
        if c == '"':
            q = i
            while q < n and text[q] == '"':
                q += 1
            if q - i >= 3:
                # the last three quotes close the raw string; any leading quote is content
                stack.pop()
            i = q
            continue
        if c == "$" and i + 1 < n and text[i + 1] == "{":
            i += 2
            stack.append(["template", 1])
            continue
        i += 1

    if len(stack) != 1:  # pragma: no cover - defensive: malformed source
        raise ValueError(f"unbalanced string/comment state: {stack}")
    return "".join(out)


DECL_RE = re.compile(r"\b(?P<kw>class|object|interface)\s+(?P<name>[A-Za-z_]\w*)", re.M)
PACKAGE_RE = re.compile(r"^\s*package\s+([\w.]+)", re.M)
TEST_ANNOTATION_RE = re.compile(r"@Test\b")
CONFIG_RE = re.compile(r"@Config\s*\(([^)]*)\)", re.S)
SDK_LIST_RE = re.compile(r"sdk\s*=\s*\[([^\]]*)\]")


@dataclass
class Declaration:
    start: int
    brace: int
    end: int
    kw: str
    name: str


def parse_declarations(text: str) -> list[Declaration]:
    decls: list[Declaration] = []
    for m in DECL_RE.finditer(text):
        before = text[max(0, m.start() - 3) : m.start()].rstrip()
        if before.endswith("::") or before.endswith("."):
            continue
        if m.start() > 0 and (text[m.start() - 1].isalnum() or text[m.start() - 1] in "_$"):
            continue
        j = m.end()
        brace = text.find("{", j)
        if brace == -1:
            continue
        header_tail = text[j:brace]
        if (
            len(header_tail) > 400
            or ";" in header_tail
            or re.search(r"\b(class|object|interface|fun|val|var)\b", header_tail)
        ):
            continue
        depth = 0
        end = -1
        for k in range(brace, len(text)):
            ch = text[k]
            if ch == "{":
                depth += 1
            elif ch == "}":
                depth -= 1
                if depth == 0:
                    end = k
                    break
        if end == -1:
            continue
        decls.append(Declaration(m.start(), brace, end, m.group("kw"), m.group("name")))
    return decls


def sdk_permutations(raw: str) -> int:
    """@Config(sdk = [34, 35]) makes Robolectric run each @Test once per SDK."""
    for m in CONFIG_RE.finditer(raw):
        sm = SDK_LIST_RE.search(m.group(1))
        if sm:
            values = [v.strip() for v in sm.group(1).split(",") if v.strip()]
            if values:
                return len(values)
    return 1


def collect_test_classes(root: pathlib.Path) -> tuple[list[TestClass], list[str]]:
    classes: dict[str, TestClass] = {}
    problems: list[str] = []
    for source_root in test_source_roots(root):
        for path in sorted(source_root.rglob("*.kt")):
            rel = path.relative_to(root).as_posix()
            raw = path.read_text(encoding="utf-8", errors="ignore")
            if "@Test" not in raw:
                continue
            text = clean_kotlin(raw)
            pkg_match = PACKAGE_RE.search(text)
            pkg = pkg_match.group(1) if pkg_match else ""
            test_positions = [m.start() for m in TEST_ANNOTATION_RE.finditer(text)]
            if not test_positions:
                continue
            decls = parse_declarations(text)
            robolectric = "RobolectricTestRunner" in raw
            permutations = sdk_permutations(raw)
            counts: dict[str, int] = {}
            meta: dict[str, tuple[int, str]] = {}
            for pos in test_positions:
                candidates = [d for d in decls if d.start <= pos <= d.end]
                if not candidates:
                    line = raw[:pos].count("\n") + 1
                    problems.append(f"{rel}:{line}: @Test 不在任何 class 内")
                    continue
                owner = min(candidates, key=lambda d: d.end - d.start)
                ancestors = sorted(
                    (d for d in candidates if d.start < owner.start and d.end > owner.end),
                    key=lambda d: d.start,
                )
                parts = [d.name for d in ancestors] + [owner.name]
                fqcn = (pkg + "." if pkg else "") + "$".join(parts)
                counts[fqcn] = counts.get(fqcn, 0) + 1
                meta[fqcn] = (text[:owner.start].count("\n") + 1, owner.kw)
            for fqcn, count in counts.items():
                line, kw = meta[fqcn]
                if fqcn in classes:
                    problems.append(
                        f"{rel}:{line}: 测试类 {fqcn} 重复定义（首见 {classes[fqcn].source}）"
                    )
                    continue
                if kw != "class":
                    problems.append(f"{rel}:{line}: {fqcn} 是 {kw} 而非 class，JUnit4 无法直接运行")
                    continue
                classes[fqcn] = TestClass(
                    fqcn=fqcn,
                    source=rel,
                    line=line,
                    tests=count,
                    sdk_permutations=permutations,
                    robolectric=robolectric,
                )
    return list(classes.values()), problems


def partition(classes: list[TestClass], total: int) -> list[list[TestClass]]:
    buckets: list[list[TestClass]] = [[] for _ in range(total)]
    loads = [0] * total
    ordered = sorted(classes, key=lambda c: (-c.weight, c.fqcn))
    for item in ordered:
        idx = min(range(total), key=lambda i: (loads[i], i))
        loads[idx] += item.weight
        buckets[idx].append(item)
    return [sorted(bucket, key=lambda c: c.fqcn) for bucket in buckets]


def fmt_summary(bucket: list[TestClass]) -> str:
    weighted = sum(c.tests * c.sdk_permutations for c in bucket)
    robo = sum(c.tests * c.sdk_permutations for c in bucket if c.robolectric)
    load = sum(c.weight for c in bucket)
    return (
        f"{len(bucket)} 个测试类，{weighted} 条预计执行用例"
        f"（其中 Robolectric {robo}），估算权重 {load}"
    )


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--root", default=".", help="仓库根目录（默认当前目录）")
    parser.add_argument("--total", type=int, default=4, help="分片总数（默认 4）")
    parser.add_argument("--shard", type=int, help="输出该编号分片（0-based）")
    parser.add_argument("--output", help="把分片 FQCN 列表写入文件（每行一个）")
    parser.add_argument("--list", action="store_true", help="列出所有测试类及其分片")
    parser.add_argument("--verify", action="store_true", help="校验全覆盖、零重复、零遗漏")
    args = parser.parse_args(argv)

    if args.total < 1:
        parser.error("--total 必须 >= 1")
    root = pathlib.Path(args.root).resolve()

    classes, problems = collect_test_classes(root)
    if problems:
        for problem in problems:
            print(f"::error::{problem}", file=sys.stderr)
        return 1
    if not classes:
        print("::error::未找到任何含 @Test 的测试类", file=sys.stderr)
        return 1

    buckets = partition(classes, args.total)

    if args.verify:
        all_fq: list[str] = []
        failed = False
        for idx, bucket in enumerate(buckets):
            print(f"分片 {idx}/{args.total}：{fmt_summary(bucket)}")
            if not bucket:
                print(f"::error::分片 {idx} 为空", file=sys.stderr)
                failed = True
            all_fq.extend(c.fqcn for c in bucket)
        expected = sorted(c.fqcn for c in classes)
        if len(all_fq) != len(set(all_fq)):
            dupes = sorted({x for x in all_fq if all_fq.count(x) > 1})
            print(f"::error::分片间重复测试类：{dupes[:10]}", file=sys.stderr)
            failed = True
        if sorted(all_fq) != expected:
            missing = sorted(set(expected) - set(all_fq))
            extra = sorted(set(all_fq) - set(expected))
            print(f"::error::覆盖不完整：缺失 {missing[:10]} 多余 {extra[:10]}", file=sys.stderr)
            failed = True
        if failed:
            return 1
        raw_annotations = sum(c.tests for c in classes)
        print(
            f"校验通过：{len(classes)} 个测试类 / {raw_annotations} 条 @Test 注解"
            f"（计入多 SDK 组合后 {sum(c.tests * c.sdk_permutations for c in classes)} 条）"
            f" → {args.total} 个分片互不重叠、并集完整。"
        )
        return 0

    if args.list:
        for idx, bucket in enumerate(buckets):
            for c in bucket:
                print(
                    f"{idx}\t{c.fqcn}\t{c.tests}\t{c.sdk_permutations}\t"
                    f"{'robo' if c.robolectric else 'jvm'}\t{c.weight}\t{c.source}:{c.line}"
                )
        return 0

    if args.shard is None:
        parser.error("需要 --shard（或使用 --verify / --list）")
    if not 0 <= args.shard < args.total:
        parser.error(f"--shard 必须在 0..{args.total - 1} 之间")

    lines = [c.fqcn for c in buckets[args.shard]]
    payload = "\n".join(lines) + "\n"
    if args.output:
        out_path = pathlib.Path(args.output)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(payload, encoding="utf-8")
        print(
            f"分片 {args.shard}/{args.total}：{fmt_summary(buckets[args.shard])} → {out_path}",
            file=sys.stderr,
        )
    else:
        sys.stdout.write(payload)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
