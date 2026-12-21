#!/usr/bin/env bash
# 统一 Gradle 调用包装（CI 专用，不改变任何门禁任务与检查项）：
#
#   1) 离线优先：当共享依赖缓存 `gradle-deps-*` 精确命中（GRADLE_OFFLINE_EXACT=true）时，
#      先带 `--offline` 起跑，完全不访问 Maven Central；只有离线因“缓存缺件 / 离线不可用”
#      失败时才回退联网。若离线失败是真实编译 / 测试 / Lint / Detekt 门禁失败，立即原样退出，
#      绝不用联网重试掩盖。
#   2) 精准识别纯网络抖动：`Could not resolve ...`、`HTTP 429 / Too Many Requests`、`503`、
#      `Read timed out`、`Connection reset`、`SocketTimeoutException`、`UnknownHostException` 等
#      才触发单步重试；编译错误、测试断言失败、Lint / Detekt 违规一律不重试、立即失败。
#   3) 指数退避：联网首次尝试失败后最多再重试 GRADLE_RETRY_MAX_RETRIES 次（默认 2），
#      等待 20s → 60s（GRADLE_RETRY_BACKOFF_BASE 可调）。
#
# 用法：
#   GRADLE_OFFLINE_EXACT=true bash .github/scripts/gradle-retry.sh \
#       --name "静态检查" --log "$RUNNER_TEMP/gradle-static.log" -- \
#       ./gradlew :app:compileReleaseKotlin :app:lintRelease --no-daemon --build-cache
set -uo pipefail

LOG=""
NAME="Gradle"
while [ $# -gt 0 ]; do
  case "$1" in
    --log)  LOG="${2:-}"; shift 2 ;;
    --name) NAME="${2:-Gradle}"; shift 2 ;;
    --)     shift; break ;;
    -*)     echo "::error::gradle-retry.sh 未知参数：$1" >&2; exit 2 ;;
    *)      break ;;
  esac
done

if [ $# -eq 0 ]; then
  echo "::error::gradle-retry.sh 缺少 Gradle 命令" >&2
  exit 2
fi
CMD=("$@")
OFFLINE_EXACT="${GRADLE_OFFLINE_EXACT:-false}"
MAX_RETRIES="${GRADLE_RETRY_MAX_RETRIES:-2}"
BACKOFF_BASE="${GRADLE_RETRY_BACKOFF_BASE:-20}"
if [ -z "$LOG" ]; then
  LOG="$(mktemp "${TMPDIR:-/tmp}/gradle-retry-XXXXXX.log")"
fi
mkdir -p "$(dirname "$LOG")"
: > "$LOG"

# ---------- 纯网络抖动特征（任一命中才考虑重试） ----------
NET_PATTERNS=(
  'HTTP 429'
  'Too Many Requests'
  'status code 429'
  'status code: 429'
  'HTTP 503'
  'Service Unavailable'
  'status code 503'
  'status code: 503'
  'Could not resolve all files'
  'Could not resolve all dependencies'
  'Could not resolve all artifacts'
  'Could not resolve all variants'
  'Could not resolve plugin'
  'Could not resolve '
  'Could not GET '
  'Could not HEAD '
  'Could not download '
  'Unable to download'
  'Read timed out'
  'Connect timed out'
  'Connection reset'
  'Connection refused'
  'SocketTimeoutException'
  'ConnectTimeoutException'
  'UnknownHostException'
  'Remote host closed'
  'Remote host terminated'
  'Premature EOF'
  'SSLHandshakeException'
  'SocketException'
  'EOFException'
  'No cached version of'
  'available for offline mode'
  'was not found in any of the following sources'
  'could not resolve plugin artifact'
  'offline mode'
  'Cannot resolve external dependency'
  'offline mode'
  'Could not access'
  'Temporary failure in name resolution'
  'Network is unreachable'
  'MavenArtifactFetcher'
)
NET_REGEX="$(IFS='|'; echo "${NET_PATTERNS[*]}")"

# ---------- 真实门禁失败特征（命中则绝不重试） ----------
# Robolectric 测试期自行从 Maven Central 下载 android-all 时的网络失败是例外：
# 日志里既有 “There were failing tests” 又有 MavenArtifactFetcher + IOException/429，应允许重试。
GENUINE_PATTERNS=(
  'There were failing tests'
  'Lint found [0-9]+ error'
  '^e: file:///'
  '^error: '
  'Compilation error'
  '[^[:space:]]+\.kt:[0-9]+:[0-9]+: .*\[[A-Za-z][A-Za-z0-9]+\][[:space:]]*$'
)
GENUINE_REGEX="$(IFS='|'; echo "${GENUINE_PATTERNS[*]}")"

is_robolectric_network() {
  local f="$1"
  grep -q 'MavenArtifactFetcher' "$f" 2>/dev/null \
    && grep -qE 'IOException|429|Too Many Requests|timed out|Connection|Socket' "$f" 2>/dev/null
}

is_genuine_failure() {
  local f="$1"
  if grep -qE "$GENUINE_REGEX" "$f" 2>/dev/null; then
    is_robolectric_network "$f" && return 1
    return 0
  fi
  return 1
}

is_network_jitter() {
  local f="$1"
  grep -qE "$NET_REGEX" "$f" 2>/dev/null
}

matched_reason() {
  local f="$1"
  local hit
  hit="$(grep -m1 -oE "$NET_REGEX" "$f" 2>/dev/null | head -n 1 || true)"
  if [ -n "$hit" ]; then echo "$hit"; else echo "网络异常"; fi
}

echo "▶ [${NAME}] 命令：${CMD[*]}"

# ---------- 离线首跑（仅当共享依赖缓存精确命中） ----------
if [ "$OFFLINE_EXACT" = "true" ]; then
  echo "▶ [${NAME}] 共享依赖缓存精确命中 → 优先 --offline 离线起跑"
  "${CMD[0]}" --offline "${CMD[@]:1}" 2>&1 | tee "$LOG"
  code=${PIPESTATUS[0]}
  if [ "$code" -eq 0 ]; then
    echo "✔ [${NAME}] 离线起跑成功（未访问 Maven Central）"
    exit 0
  fi
  if is_genuine_failure "$LOG"; then
    echo "::error::[${NAME}] 离线执行出现真实门禁失败（exit ${code}），直接判失败、不回退联网"
    exit "$code"
  fi
  echo "::warning::[${NAME}] 离线缓存缺件或离线不可用（exit ${code}，命中：$(matched_reason "$LOG")），回退联网解析"
fi

# ---------- 联网尝试 + 指数退避重试 ----------
attempt=0
total=$((MAX_RETRIES + 1))
while :; do
  attempt=$((attempt + 1))
  echo "▶ [${NAME}] 联网构建 第 ${attempt}/${total} 次"
  "${CMD[@]}" 2>&1 | tee "$LOG"
  code=${PIPESTATUS[0]}
  if [ "$code" -eq 0 ]; then
    echo "✔ [${NAME}] 第 ${attempt}/${total} 次联网构建成功"
    exit 0
  fi
  if is_genuine_failure "$LOG"; then
    echo "::error::[${NAME}] 真实门禁失败（非纯网络抖动，exit ${code}），不重试"
    exit "$code"
  fi
  if ! is_network_jitter "$LOG"; then
    echo "::error::[${NAME}] 非网络抖动失败（exit ${code}），不重试"
    exit "$code"
  fi
  if [ "$attempt" -gt "$MAX_RETRIES" ]; then
    echo "::error::[${NAME}] 纯网络抖动（$(matched_reason "$LOG")）连续 ${total} 次失败，已达重试上限"
    exit "$code"
  fi
  delay=$(( BACKOFF_BASE * (3 ** (attempt - 1)) ))
  echo "::warning::[${NAME}] 命中纯网络抖动（$(matched_reason "$LOG")），${delay}s 后指数退避重试（第 ${attempt}/${MAX_RETRIES} 次重试）"
  sleep "$delay"
done
