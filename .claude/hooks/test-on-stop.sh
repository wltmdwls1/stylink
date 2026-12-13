#!/usr/bin/env bash
# Stop hook: Claude가 끝내기 전에 hook이 직접 테스트를 돌려 "정말 초록불인지" 확인
# exit 0 = 끝내도 됨 / exit 2 = 못 끝냄 (stderr가 Claude에게 이어서 할 일로 전달)

input=$(cat)
LIMIT=2                                     # 고치기 재시도 최대 횟수
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0

# 0) jq가 없으면 횟수를 못 세서 무한 반복 위험 → 검사하지 않고 끝냄 (경고만)
if ! command -v jq >/dev/null 2>&1; then
  echo "jq가 없어 끝내기 전 테스트 검사를 건너뜀 (설치: winget install jqlang.jq)" >&2
  exit 1
fi
sid=$(echo "$input" | jq -r '.session_id // "nosession"')
active=$(echo "$input" | jq -r '.stop_hook_active // false')
state="${TMPDIR:-/tmp}/stylink-stop-${sid//[^A-Za-z0-9_-]/_}"

# 1) 사용자 요청 후 처음 끝내려는 거면 횟수 초기화
[[ "$active" == "true" ]] || rm -f "$state"
n=$(cat "$state" 2>/dev/null || echo 0)

# 2) 이미 "멈추고 보고하라"고 알린 뒤면 다시 돌리지 않고 끝내게 함
if (( n > LIMIT )); then rm -f "$state"; exit 0; fi

# 3) 바뀐 파일: push 안 한 커밋 + 커밋 안 한 변경 + 새 파일
if base=$(git merge-base '@{u}' HEAD 2>/dev/null); then :; else base=HEAD; fi
changed=$( { git diff --name-only "$base"; git ls-files --others --exclude-standard; } 2>/dev/null )
echo "$changed" | grep -qE '\.(java|gradle|sql)$' || exit 0

# 4) 옛날 결과를 지우고 테스트 실행
#    Java 17 + 한국어 Windows는 출력이 MS949 → hook 메시지(UTF-8)와 섞여 한글이 깨짐 → 이 실행만 UTF-8로
log=$(mktemp)
JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8" ./gradlew cleanTest test --console=plain >"$log" 2>&1; rc=$?

# 5) 실행된 테스트 수 vs 소스의 테스트 표시 수 (enabled=false, exclude 대비)
ran=0
for f in $(find . -path '*/build/test-results/test/*.xml' -not -path './.git/*' 2>/dev/null); do
  t=$(grep -o -m1 'tests="[0-9]*"' "$f" | grep -o '[0-9]*'); ran=$(( ran + ${t:-0} ))
done
TEST_RE='@(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b'
src=$(find . -path '*/src/test/*' -name '*.java' -not -path '*/build/*' -not -path './.git/*' -print0 2>/dev/null \
      | xargs -0 cat 2>/dev/null | grep -vE '^[[:space:]]*//' | grep -oE "$TEST_RE" | wc -l)

if (( rc == 0 && ran >= src )); then rm -f "$state" "$log"; exit 0; fi

# 6) 실패 → 횟수 +1
n=$(( n + 1 )); echo "$n" >"$state"
summary=$(grep -E 'FAILED|tests completed|error:|What went wrong' -A2 "$log" | head -25)
SCOPE="이번 요청에서 바꾼 코드가 아니면 고치지 말고 사용자에게 먼저 알리세요."

# 6-1) 환경 문제(DB·네트워크·비밀번호)는 코드로 못 고침 → 재시도 없이 바로 보고
if grep -qiE 'Communications link failure|Connection refused|Access denied for user|DB_PASSWORD|UnknownHostException|Could not (resolve|GET)' "$log"; then
  echo "$(( LIMIT + 1 ))" >"$state"
  printf '테스트가 환경 문제로 실패했어요(DB·네트워크·환경변수 등). 코드를 고치지 말고, 아래 내용을 사용자에게 보고하고 끝내세요.\n%s\n' "$summary" >&2
  rm -f "$log"; exit 2
fi

if (( rc == 0 )); then
  why="테스트 명령은 성공했지만 실행된 테스트가 ${ran}개로, 소스의 테스트 ${src}개보다 적어요. 테스트가 꺼지거나(enabled=false) 빠졌는지(exclude) 확인하세요."
else
  why="테스트가 실패했어요."
fi
if (( n <= LIMIT )); then
  printf '%s (재시도 %d/%d) 테스트는 명세이니 테스트가 아니라 코드를 고치세요. %s\n%s\n' "$why" "$n" "$LIMIT" "$SCOPE" "$summary" >&2
else
  printf '%s 재시도 %d번을 다 썼어요. 더 고치지 말고, 무엇이 왜 실패하는지 사용자에게 보고하고 끝내세요.\n%s\n' "$why" "$LIMIT" "$summary" >&2
fi
rm -f "$log"; exit 2
