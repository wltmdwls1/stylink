#!/usr/bin/env bash
# Stop hook: 이미 push된 Flyway V 파일이 바뀌었는지 "결과(파일 변화)"로 확인
#   - 명령 모양과 상관없이 잡음 (PreToolUse Flyway hook이 놓친 길의 뒷받침)
#   - 걸리면 고치게 하지 않고 "보고하고 끝내"를 요청마다 한 번만 (고치기는 사람이)
# exit 0 = 끝내도 됨 / exit 2 = 못 끝냄 (stderr가 Claude에게 전달)

input=$(cat)
cd "${CLAUDE_PROJECT_DIR:-.}" || exit 0
MIG='domain/src/main/resources/db/migration'

# 0) jq가 없으면 "보고 한 번"을 셀 수 없어 무한 반복 위험 → 검사 건너뜀 (경고만, 확인용이라 fail-open)
if ! command -v jq >/dev/null 2>&1; then
  echo "jq가 없어 push된 Flyway 파일 확인을 건너뜀 (설치: winget install jqlang.jq)" >&2
  exit 1
fi
sid=$(echo "$input" | jq -r '.session_id // "nosession"')
active=$(echo "$input" | jq -r '.stop_hook_active // false')
state="${TMPDIR:-/tmp}/stylink-migration-${sid//[^A-Za-z0-9_-]/_}"

# 1) 사용자 요청 후 처음 끝내려는 거면 기록 초기화 / 이번 요청에서 이미 보고했으면 통과
[[ "$active" == "true" ]] || rm -f "$state"
[[ -f "$state" ]] && exit 0

# 2) 기준점: push된 상태(@{u}) → 없으면 origin/main → 둘 다 없으면 비교 대상 없음(통과)
#    읽기만 함: fetch·pull·브랜치 이동 안 함
if ref=$(git rev-parse --abbrev-ref '@{u}' 2>/dev/null); then :
elif git rev-parse --verify -q origin/main >/dev/null; then ref=origin/main
else exit 0; fi

# 3) push된 V 파일의 수정(M)·삭제(D)·이름 바뀜(R) — 커밋했든 안 했든 지금 폴더 기준, 새 파일(A)은 정상이라 제외
#    줄바꿈 경고(autocrlf)만 끔 — 2>/dev/null은 진짜 오류까지 숨겨 "변경 없음"으로 둔갑(fail-open) → 안 씀
bad=$(git -c core.safecrlf=false diff --name-status --diff-filter=MDR "$ref" -- "$MIG")
[[ -z "$bad" ]] && exit 0

# 4) 보고 요청 (한 번만)
touch "$state"
olds=$(echo "$bad" | awk -F'\t' '{print $2}' | tr '\n' ' ')
printf '%s\n' \
  "이미 push된 Flyway 파일이 바뀌었어요 (기준: $ref). 다른 PC DB와 체크섬이 달라져 서버가 안 뜰 수 있어요." \
  "어떤 도구로도 직접 되돌리지 말고, 아래 내용을 사용자에게 보고하고 끝내세요." \
  "$bad" \
  "사람이 되돌리는 명령: git restore --source=$ref --staged --worktree -- $olds" \
  "(이름이 바뀐 경우(R) 새 이름 파일은 지워야 해요. 원래 하려던 스키마 변경은 새 V 파일로 만드세요.)" >&2
exit 2
