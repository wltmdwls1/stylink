#!/usr/bin/env bash
# 커밋된 Flyway V 파일 수정 차단 (커밋 전 새 V 파일은 허용)
# exit 0 = 통과 / exit 2 = 차단 (stderr 메시지가 AI에게 이유로 전달)

input=$(cat)

# 1) migration과 상관없는 호출은 바로 통과 (jq가 없어도 일반 작업은 안 막힘)
echo "$input" | grep -qiE 'db[/\\]+migration' || exit 0

# 2) 여기부터는 막기용 → 검사 못 하면 막는다 (fail-closed)
if ! command -v jq >/dev/null 2>&1; then
  echo "jq가 없어 Flyway 보호 검사를 못 해요. 안전을 위해 차단 (설치: winget install jqlang.jq)" >&2
  exit 2
fi
tool=$(echo "$input" | jq -r '.tool_name') || { echo "입력 JSON 해석 실패 — 차단" >&2; exit 2; }

# 3) 길 A: Edit / Write → 커밋된 V 파일이면 차단
if [[ "$tool" == "Edit" || "$tool" == "Write" ]]; then
  fp=$(echo "$input" | jq -r '.tool_input.file_path')
  fp="${fp//\\//}"                                   # Windows 역슬래시 → /
  [[ "$fp" =~ /db/migration/V[^/]*\.sql$ ]] || exit 0
  if git -C "$(dirname "$fp")" ls-files --error-unmatch -- "$(basename "$fp")" >/dev/null 2>&1; then
    echo "커밋된 Flyway 파일($(basename "$fp"))은 수정 금지예요. 변경은 새 V 파일로 만드세요." >&2
    exit 2
  fi
  exit 0
fi

# 4) 길 B: Bash → migration 경로 + 수정 명령이 같이 있으면 차단
if [[ "$tool" == "Bash" ]]; then
  cmd=$(echo "$input" | jq -r '.tool_input.command')
  if echo "$cmd" | grep -qE 'db/migration' && \
     echo "$cmd" | grep -qE '(sed|perl) +-i|(^|[ ;&|])(rm|mv|cp|tee|truncate)( |$)|>'; then
    echo "Bash로 migration 폴더를 수정할 수 없어요. 새 V 파일은 Write 도구로 만드세요." >&2
    exit 2
  fi
fi
exit 0
