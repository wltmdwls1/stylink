#!/usr/bin/env bash
# 테스트 꼼수 차단: 테스트 삭제·이동·끄기 (정당한 경우는 사람이 직접 실행)
# exit 0 = 통과 / exit 2 = 차단 (stderr 메시지가 AI에게 이유로 전달)

input=$(cat)
ASK="꼭 필요하면 작업을 멈추고, 사람에게 이유를 설명한 뒤 직접 실행해 달라고 요청하세요."

# 1) 테스트 폴더와 상관없는 호출은 바로 통과 (jq가 없어도 일반 작업은 안 막힘)
echo "$input" | grep -qiE 'src[/\\]+test' || exit 0

# 2) 여기부터는 막기용 → 검사 못 하면 막는다 (fail-closed)
if ! command -v jq >/dev/null 2>&1; then
  echo "jq가 없어 테스트 보호 검사를 못 해요. 안전을 위해 차단 (설치: winget install jqlang.jq)" >&2
  exit 2
fi
tool=$(echo "$input" | jq -r '.tool_name') || { echo "입력 JSON 해석 실패 — 차단" >&2; exit 2; }

# 주석(//) 줄은 빼고 센다 — "// @Test"로 주석 처리하는 꼼수도 '감소'로 잡힘
count() { grep -vE '^[[:space:]]*//' | grep -oE "$1" | wc -l; }
TEST_RE='@(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b'
OFF_RE='@(Disabled|Ignore)\b'

# 3) 길 A: Edit / Write → 테스트 .java에서 "돌아가는 테스트"가 줄면 차단
if [[ "$tool" == "Edit" || "$tool" == "Write" ]]; then
  fp=$(echo "$input" | jq -r '.tool_input.file_path')
  fp="${fp//\\//}"                                   # Windows 역슬래시 → /
  [[ "$fp" =~ /src/test/.*\.java$ ]] || exit 0
  if [[ "$tool" == "Edit" ]]; then
    before=$(echo "$input" | jq -r '.tool_input.old_string')
    after=$(echo "$input"  | jq -r '.tool_input.new_string')
  else
    before=$( [[ -f "$fp" ]] && cat "$fp" )          # 새 파일이면 빈 내용
    after=$(echo "$input" | jq -r '.tool_input.content')
  fi
  t0=$(echo "$before" | count "$TEST_RE"); t1=$(echo "$after" | count "$TEST_RE")
  d0=$(echo "$before" | count "$OFF_RE");  d1=$(echo "$after" | count "$OFF_RE")
  if (( t1 < t0 )); then
    echo "테스트 개수가 줄어요($t0 → $t1, $(basename "$fp")). 테스트는 명세라 지우지 말고 코드를 고치세요. $ASK" >&2
    exit 2
  fi
  if (( d1 > d0 )); then
    echo "@Disabled/@Ignore를 새로 붙일 수 없어요($(basename "$fp")). 테스트를 끄지 말고 코드를 고치세요. $ASK" >&2
    exit 2
  fi
  exit 0
fi

# 4) 길 B: Bash / PowerShell → 테스트 폴더 + 삭제·이동·덮어쓰기 명령이면 차단
#    (수정은 개수 검사가 되는 Edit/Write로만 하게 한다)
if [[ "$tool" == "Bash" || "$tool" == "PowerShell" ]]; then
  cmd=$(echo "$input" | jq -r '.tool_input.command')
  if echo "$cmd" | grep -qiE 'src[/\\]+test' && \
     echo "$cmd" | grep -qiE '(^|[ ;&|(])(git +)?(rm|mv|del|erase|move|ren|rename|remove-item|move-item|rename-item|ri|mi|rni|cp|tee|truncate|set-content|out-file|sc)( |$)|(sed|perl) +-i|>'; then
    echo "명령으로 테스트 파일을 지우거나 옮기거나 덮어쓸 수 없어요. 수정은 Edit/Write 도구로 하세요. 삭제·이동은 $ASK" >&2
    exit 2
  fi
fi
exit 0
