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

# 4) 길 B: Bash / PowerShell → migration 경로 + 수정 명령이 같이 있으면 차단
#    git checkout / restore 는 옛 커밋 지정 여부와 상관없이 전부 차단 (A안 — 모양을 쫓지 않음)
if [[ "$tool" == "Bash" || "$tool" == "PowerShell" ]]; then
  cmd=$(echo "$input" | jq -r '.tool_input.command')
  cmd="${cmd//\\//}"                                 # PowerShell 역슬래시 경로 → /
  edit_pat='(sed|perl) +-i|>'
  edit_pat+='|(^|[ ;&|(])(rm|mv|cp|tee|truncate|del|erase|ri|rd|rmdir|move|copy|mi|cpi|ni|sc|ac)( |$)'
  edit_pat+='|git +(checkout|restore|rm|mv)( |$)'
  edit_pat+='|remove-item|move-item|copy-item|rename-item|new-item|set-content|add-content|clear-content|out-file'
  if echo "$cmd" | grep -qiE 'db/+migration' && echo "$cmd" | grep -qiE "$edit_pat"; then
    echo "명령으로 migration 폴더를 바꿀 수 없어요 (삭제·이동·덮어쓰기·git checkout/restore 포함). 새 V 파일은 Write 도구로 만드세요. 꼭 필요하면 멈추고, 사람에게 이유를 설명한 뒤 직접 실행해 달라고 요청하세요." >&2
    exit 2
  fi
fi
exit 0
