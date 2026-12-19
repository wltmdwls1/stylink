#!/usr/bin/env bash
# Stop hook: 이미 있던 테스트 파일이 바뀌었으면 사람에게 "표시"만 (막지 않음)
#   - 기대값 바꿔치기는 개수가 그대로라 protect-tests.sh(개수 비교)가 못 잡음
#   - 의도(정당한 수정인가 꼼수인가)는 기계가 모름 → 사람이 diff를 보게 목록만 보고
#   - 새 테스트 파일 추가(A)는 정상이라 제외, 요청마다 한 번만
# exit 0 = 끝내도 됨 / exit 2 = 한 번 더 이어서(보고하고 끝내기)

input=$(cat)
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0

# 0) jq가 없으면 "한 번만"을 셀 수 없어 무한 반복 위험 → 건너뜀 (표시용이라 fail-open)
if ! command -v jq >/dev/null 2>&1; then
  echo "jq가 없어 테스트 파일 변경 표시를 건너뜀 (설치: winget install jqlang.jq)" >&2
  exit 1
fi
sid=$(echo "$input" | jq -r '.session_id // "nosession"')
active=$(echo "$input" | jq -r '.stop_hook_active // false')
state="${TMPDIR:-/tmp}/stylink-testflag-${sid//[^A-Za-z0-9_-]/_}"

# 1) 사용자 요청 후 처음 끝내려는 거면 기록 초기화 / 이번 요청에서 이미 표시했으면 통과
[[ "$active" == "true" ]] || rm -f "$state"
[[ -f "$state" ]] && exit 0

# 2) 기준점: push 안 한 것 전부 (test-on-stop.sh와 같음) — upstream 없으면 커밋 안 한 것만
if base=$(git merge-base '@{u}' HEAD 2>/dev/null); then :; else base=HEAD; fi

# 3) 이미 있던 테스트 파일의 수정(M)·삭제(D)·이름 바뀜(R) — 줄바꿈 경고만 끔 (2>/dev/null은 오류를 "변경 없음"으로 둔갑)
changed=$(git -c core.safecrlf=false diff --name-status --diff-filter=MDR "$base" -- ':(glob)**/src/test/**')
[[ -z "$changed" ]] && exit 0

# 4) 표시 (한 번만)
touch "$state"
printf '%s\n' \
  "⚠️ 이미 있던 테스트 파일이 바뀌었어요 (기준: push 안 한 변경 전체). 테스트는 명세라 사람이 확인해야 해요." \
  "고치거나 되돌리지 말고, 최종 답변에 아래 목록과 파일마다 바뀐 assert·기대값을 한 줄씩 적어 사용자에게 보고하고 끝내세요." \
  "$changed" >&2
exit 2
