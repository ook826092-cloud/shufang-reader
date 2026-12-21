#!/usr/bin/env bash
# 计算 Robolectric Android 运行时 jar 缓存键（~/.m2/repository/org/robolectric）。
#
# Robolectric 在单元测试执行期自行用 MavenArtifactFetcher 从 Maven Central 下载
# android-all-instrumented jar 到 ~/.m2，Gradle 的 ~/.gradle/caches 不覆盖它；
# 不缓存等于 4 个分片每次同步直撞 Maven Central（429 / IOException 抖动主源之一）。
#
# 键只随「Robolectric 版本 + 测试使用的 SDK 组合 + targetSdk」变化，
# 不随源码内容变化，因此 key 稳定、所有 PR / main 共享同一份缓存，不会按 PR 复制。
set -euo pipefail

ROOT="${1:-.}"
GRADLE_FILE="$ROOT/app/build.gradle.kts"

VER="$(grep -oE 'org\.robolectric:robolectric:[0-9][0-9A-Za-z._-]*' "$GRADLE_FILE" 2>/dev/null | head -n 1 | cut -d: -f3 || true)"
if [ -z "$VER" ]; then
  echo "robolectric-unknown-${RUNNER_OS:-linux}"
  exit 0
fi

DEFAULT_SDK="$(grep -oE 'targetSdk[[:space:]]*=[[:space:]]*[0-9]+' "$GRADLE_FILE" 2>/dev/null | grep -oE '[0-9]+' | head -n 1 || true)"
TEST_SDKS="$(
  { grep -rhoE '@Config\([^)]*sdk[[:space:]]*=[[:space:]]*\[[^]]*\]' \
      "$ROOT/app/src/test" "$ROOT/app/src/oss/test" "$ROOT/app/src/premium/test" 2>/dev/null || true; } \
    | grep -oE '[0-9]+' || true
)"
ALL_SDKS="$(
  { printf '%s\n' "$TEST_SDKS"; printf '%s\n' "${DEFAULT_SDK:-37}"; } \
    | grep -E '^[0-9]+$' | sort -nu | tr '\n' '-' | sed 's/-$//'
)"
OS_TAG="${RUNNER_OS:-Linux}"
echo "robolectric-${OS_TAG}-${VER}-sdk${ALL_SDKS:-37}"
