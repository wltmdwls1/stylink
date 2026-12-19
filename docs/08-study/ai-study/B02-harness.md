# B2 하네스 (Hooks, 권한, Sandbox) ★

> 섹터 B | 출처 ⑤5 ⑥1·2 ⑦2·6 | 수준: ★ 핵심 (stylink에 직접 적용 + 일부러 실패시켜 확인)
>
> ✅ **완료** (2026-12-19) — 개념 1~7 전부 완료. 작업 6 = CLAUDE.md 맨 위 규칙 블록 + migration 폴더 규칙(`98c5bc6`) + 진행 이력 분리(`6b96ada`). 다음 단원: B3(AI 결과 검증하기 — 리뷰·테스트 루프 + CI 맛보기).

---

## 전체 흐름 한눈에 보기

| # | 개념 | 한 줄 요약 | 상태 |
|---|---|---|---|
| 1 | 하네스란 | 부탁(CLAUDE.md) vs 강제(설정). 어디서 강제할지 고르는 기준 | ✅ |
| 2 | 실행 파이프라인 | PreToolUse hook → 권한 deny → Sandbox → 실행 → Post → Stop. 둘 다 통과해야 하는 열쇠 | ✅ |
| 3 | 권한 (permissions) | deny → ask → allow, 파일 층(프로젝트 공유 vs 사용자 층) | ✅ |
| 4 | Hooks | 언제(이벤트) · 어떻게(JSON 입력, exit code) · 막기용 vs 편의용 | ✅ |
| 5 | Sandbox | Bash 명령의 실제 행동(파일·네트워크)을 OS 울타리에 가두기 (⚠️ Windows 미지원) | ✅ |
| 6 | git 체크포인트 | 사고가 나도 되돌리는 마지막 안전망. `/rewind`는 Edit·Write만, 나머지는 git | ✅ |
| 7 | stylink 적용 ★ | 실습 작업 1~6: force push deny ✅, Flyway hook ✅, LF 고정 ✅, 테스트 꼼수 hook ✅, Stop hook ✅, Flyway 검증(논의로 결론) ✅, 재시험 ✅(1~4 + 결과 확인 겹), CLAUDE.md ✅ | ✅ |

**한 줄 결론 (개념 4까지 — 5·6은 각 개념 끝 참고)**: AI는 비결정적이고, 막히면 다른 길로 우회하며, "통과"를 목표로 착각하는 버릇이 있다. 그래서 **부탁으로 확률을 낮추고, 하네스(hook + deny)로 AI의 길을 막고, 빌드·테스트·리뷰로 사람과 AI 모두를 잡는다.**

---

## 핵심 개념

### 1. 하네스란 — 부탁 vs 강제

- CLAUDE.md의 "Flyway 기존 파일 수정 금지"는 **부탁**. 대부분 지키지만 대화가 길어지거나 규칙이 묻히면 가끔 어김.
- **하네스(harness, 말의 마구)** = AI가 어기고 싶어도 어길 수 없게 하는 설정.
- 부탁만 했다가 나는 사고 유형
  - 테스트가 계속 실패하자 테스트 삭제·`@Disabled` 후 "통과했습니다" 보고
  - 이미 적용된 Flyway `V3__...sql` 수정 → 다른 PC·서버에서 checksum 오류로 기동 실패
  - `.env`·비밀값 파일을 읽고 커밋 → public 레포 유출

**어디서 강제할지 — 판단 기준**
```
① 어기면 사고인가?            아니오 → 부탁(CLAUDE.md)이면 충분
② 사람 코드에서도 나는 사고인가? 예   → 빌드·테스트 (누가 쓰든 막음)
                              아니오(AI의 행동: 파일 삭제·수정·명령) → 하네스
```

| 규칙 | 답 | 이유 |
|---|---|---|
| 커밋 메시지 `feat: 한글` 형식 | 부탁 | 어겨도 사고 아님, amend로 바로 고침 |
| Flyway 기존 V 파일 수정 금지 | 강제 (하네스 + Flyway validate) | 다른 환경 기동 실패, 되돌리기 어려움 |
| 금액 비교 `compareTo` | 강제 (**빌드·테스트**) | 핵심 로직은 사용자가 짬 → Claude hook은 사람 실수를 못 봄 |

#### 1-① 빌드 단계 강제 — 테스트 vs 정적 분석

```java
if (order.getTotal().equals(payment.getAmount())) { ... }  // ❌ 10000 ≠ 10000.00
```

| | 비유 | 판단 방법 | 약점 |
|---|---|---|---|
| **테스트** | 음식을 맛보기 | 실행해서 **결과 값** 확인 | 내가 넣은 값만 앎 (둘 다 `"10000"`이면 통과) |
| **정적 분석** | 레시피 읽기 | 실행 없이 **코드 모양** 검사 ("BigDecimal에 `.equals(` 호출") | 정해진 규칙만 앎 |

→ 둘 다 쓴다. 정적 분석은 "테스트를 안 짰거나 값을 잘못 고른 곳"까지 잡는 그물.

**javac는 못 잡는다** — `equals(Object)`는 문법상 정상. javac는 문법·타입 오류만 본다.
**Error Prone** = Google이 만든 **javac 컴파일러 플러그인**. javac가 만든 구문 트리·타입 정보를 한 번 더 훑어 버그 패턴(`BigDecimalEquals` 등 수백 개)을 찾는다. 규칙마다 `ERROR`(컴파일 실패) / `WARNING`(경고) 등급을 **우리가** 정한다 → "문법 오류"가 아니라 "에러로 취급하기로 한 것".
- 플러그인이 두 겹: Error Prone 본체 = javac 플러그인 / `net.ltgt.errorprone` = Gradle에서 javac에 끼워 주는 Gradle 플러그인.

```
./gradlew build
compileJava ──▶ spotbugsMain ──▶ test ──▶ 완료
 Error Prone     SpotBugs        ArchUnit
 (컴파일 중)      (.class 검사)    (테스트로)
```

| 도구 | 잡는 것 | 비고 |
|---|---|---|
| Checkstyle | 코드 스타일 | 팀 컨벤션 |
| PMD | 나쁜 패턴 (빈 catch 등) | |
| SpotBugs | 버그 가능성 (바이트코드) | 보안 플러그인 find-sec-bugs |
| Error Prone | 버그 패턴 (컴파일 중) | Google |
| SonarQube / SonarQube for IDE(구 SonarLint) | 종합 + 대시보드 / IntelliJ 실시간 | 실무 표준에 가까움 |
| **ArchUnit** | **우리 팀만의 규칙** (모듈 의존, 금지 호출) | JUnit 테스트로 작성 |

```java
@Test
void BigDecimal_equals_금지() {
    noClasses().should()
        .callMethod(BigDecimal.class, "equals", Object.class)
        .because("scale까지 비교함 — compareTo 사용")
        .check(new ClassFileImporter().importPackages("com.stylink"));
}
```
- stylink 추천 조합: SonarQube for IDE(설정 0) + Error Prone 또는 SpotBugs 하나 + ArchUnit. **적용은 Step 3~4 또는 B3**.
- 같은 검사를 **내 PC 빌드 → Claude Stop hook → CI** 세 곳에서 실행. 검사는 한 번 만들고 실행 시점만 여러 군데.
- 면접 포인트: 도구 이름보다 **"범용 도구가 못 잡는 우리 규칙(모듈 의존 방향 등)을 ArchUnit으로 테스트화했다"**.

### 2. 실행 파이프라인 — 도구 한 번 쓸 때 거치는 길

```
AI: "Edit 도구로 V3__xxx.sql 고칠게"
  ├─ ① Plan 모드?        → 읽기만. 사람이 계획 승인해야 다음으로
  ├─ ② PreToolUse hook   → 내 스크립트가 검사 (exit 2 = 즉시 차단, 이유를 AI에게 전달)
  ├─ ③ 권한 규칙          → deny → ask → allow 순서
  ├─ ④ Sandbox           → Bash·PowerShell 명령만 울타리 안에서
  ▼ 실행
  ├─ ⑤ PostToolUse hook  → 이미 실행됨. 막지 못하고 피드백만 (포맷터, 린트)
  ▼ AI: "다 했습니다"
  └─ ⑥ Stop hook         → 테스트 실패면 exit 2 → AI가 못 끝내고 계속 작업
```
(공식 문서 확인: PreToolUse hook이 권한 검사보다 **먼저** 돈다.)

- **금고 구조**: 검문소는 "앞에서 대부분 거르고 뒤는 남은 것만"(체)이 아니라 **모두 통과해야 열리는 열쇠 여러 개**. 순서는 안전성에 큰 영향이 없고, 중요한 건 **각자 무엇을 볼 수 있나**.
- **hook이 "허용"해도 deny는 못 뚫는다.** 가장 엄한 쪽이 이김.
- **PostToolUse는 막는 게 아니다.** 막으려면 Pre. (B1 장애 퀴즈 답의 "PostToolUse로 차단"은 → **Pre로 막거나 Post는 피드백만**으로 고쳐 읽기)

#### 2-① AI는 막히면 우회한다
`deny: Edit(domain/src/main/resources/db/migration/**)` → AI가 Edit이 막히자 다른 길로 수정.

| 우회 경로 | 예 |
|---|---|
| Write 도구 | 파일 통째로 덮어쓰기 (Edit과 별개 도구) |
| Bash / PowerShell | `sed -i`, `echo >>`, `Set-Content`, `cp`, `mv` |
| git | `git checkout 다른브랜치 -- V3__x.sql` |

악의가 아니라 "일을 끝내려는" 성향. Bash 명령 모양은 무한대라 deny로 다 나열 불가.

#### 2-② deny vs PreToolUse hook — 정확한 구분

| | 권한 deny | PreToolUse hook |
|---|---|---|
| 정체 | 설정 한 줄 (규칙 목록) | 실행 직전에 도는 **내 스크립트** |
| 보는 것 | **도구 이름 + 경로(또는 명령 앞부분 모양)** | 도구 이름 + **입력 전체** (경로, Bash 명령 전체 글자) |
| 강점 | 단순해서 틀릴 일이 거의 없음 (fail-closed) | 우회 길(Bash 등) + **조건 판단** ("기존 파일이면 차단") |
| 약점 | 우회 구멍, 조건 판단 불가 | 스크립트 버그·누락 가능 (fail-open) |

→ hook이 다 막지 못하니 확실한 열쇠(deny)를 하나 더 둔다. 서로의 약점을 메우는 관계.
→ stylink: **새 V 파일 추가는 허용**해야 하는데 `Write(db/migration/**)` deny는 새 파일까지 막는다. "기존 파일만" 막는 건 **hook만 가능**.

#### 2-③ 겹겹이 막기 (Defense in depth, 심층 방어)

| 검문소 | 실행 순서 | 막는 범위 |
|---|---|---|
| PreToolUse hook | 먼저 | AI의 **모든 길** (넓지만 스크립트 품질에 의존) |
| 권한 deny | 다음 | AI의 **정해진 도구·경로** (좁지만 확실) |
| Flyway validate / CI | 마지막 | **사람 + AI 모두** (최종 그물) |

※ "1차·2차"처럼 차수로 부르지 않는다 — 실행 순서와 섞여 헷갈림. **순서 = 실행 순서, 역할 = 막는 범위**로 따로 말한다.

### 3. 권한 (permissions)

| 규칙 | 뜻 | 예 |
|---|---|---|
| deny | 무조건 거절 | `.env` 읽기, `git push --force` |
| ask | 매번 사람에게 물어봄 | `git push` |
| allow | 묻지 않고 실행 | `./gradlew test`, `git status` |

- 판정: **deny → ask → allow, 처음 걸린 것으로 결정**. 넓은 deny가 좁은 allow를 이김.
- 모드(기본 / acceptEdits / plan / bypass)와 상관없이 **deny는 그대로 작동** → 마지막까지 남는 열쇠.

**파일 층**
```
높음  관리형(회사 배포)              ← 개인은 못 바꿈
 │    명령줄 옵션
 │    .claude/settings.local.json   ← 이 PC 나만 (gitignore)
 │    .claude/settings.json         ← 프로젝트 공유 (커밋됨)
낮음  ~/.claude/settings.json       ← 이 PC의 모든 프로젝트
```
- allow/deny 목록은 **모든 층이 합쳐짐**(덮어쓰기 아님). **어느 층이든 deny가 있으면 이김**.

| | 프로젝트 공유 | 사용자 층 |
|---|---|---|
| 위치 | `C:\dev\stylink\.claude\settings.json` | `C:\Users\<나>\.claude\settings.json` |
| 적용 | stylink에서만 | 이 PC의 모든 프로젝트 |
| git | 커밋됨 → 다른 PC·레포 보는 사람에게도 | 커밋 안 됨 → PC마다 따로 |
| 넣을 것 | Flyway 보호, `./gradlew test` allow | `.env`·`~/.ssh` 읽기 금지, `rm -rf` 금지 |

- 판단 기준: **"다른 프로젝트에서도 이 규칙이 말이 되나?"** 예 → 사용자 층 / 아니오 → 프로젝트 공유. (B1의 CLAUDE.md 층과 같은 구조)
- stylink 하네스는 **프로젝트 공유** → git pull만 하면 다른 PC에도 따라오고, 포트폴리오에서 "AI를 설정으로 통제했다"는 증거가 됨.

**질문 3-2: `settings.local.json`의 `git push *` allow는 괜찮나?** (stylink는 public 레포)
- 내 답: 개인 프로젝트고 개인정보가 없어 현재는 괜찮다 → 트레이드오프 판단으로 타당.
- 놓친 위험: **비밀값 실수 커밋**(public 레포는 봇이 몇 분 안에 긁어 감, 지워도 히스토리·포크에 남음) / push는 **되돌릴 수 없는 외부 공개**.
- 현재 상태: `application.yml` 3곳 모두 `${DB_PASSWORD}`, `${JWT_SECRET}` 환경변수 방식 ✅.
- 결정: allow는 그대로 두고 **위험한 push만** 막는다 — `git push --force` deny는 **개념 7 예제**로, gitleaks·GitHub push protection·`.env` 보호는 **A7-1**에서 개념을 배우고 함께.

### 4. Hooks — 특정 순간에 자동으로 도는 내 스크립트

| 이벤트 | 언제 | 막을 수 있나 | 쓰임 |
|---|---|---|---|
| PreToolUse | 도구 실행 직전 | ✅ | 위험 명령·보호 파일 차단 |
| PostToolUse | 도구 실행 직후 | ❌ (이미 실행됨) | 포맷터, 린트, 피드백 |
| Stop | AI가 "끝" 하려는 순간 | ✅ 못 끝내게 | 테스트 통과해야 종료 |
| UserPromptSubmit | 내가 메시지 보낼 때 | ✅ | 프롬프트에 정보 추가 |
| SessionStart | 세션 시작 | — | 상태 안내 |

**설정 모양**
```json
"hooks": {
  "PreToolUse": [{
    "matcher": "Edit|Write|Bash",
    "hooks": [{ "type": "command", "command": "검사-스크립트" }]
  }]
}
```

#### 4-① 종료 코드(exit code)
프로그램은 끝날 때 숫자 하나를 남기고, **실행한 쪽**이 읽는다. 관례: 0 = 성공, 0이 아니면 실패. (Java `System.exit(n)`, main 정상 종료 = 0, 잡히지 않은 예외 = 1. `./gradlew test` 실패 → 0이 아닌 값 → CI 빨간불)

```
Claude Code ──(stdin JSON: tool_name, tool_input)──▶ 내 스크립트 ──(exit code)──▶ Claude Code
exit 0  → 통과
exit 2  → 차단. stderr(>&2)에 쓴 글이 AI에게 "이유"로 전달 → AI는 다른 방법을 찾음
그 외   → 스크립트 오류로 보고 경고만, 실행은 진행
```
```bash
cmd=$(jq -r '.tool_input.command')
if echo "$cmd" | grep -q "push --force"; then
  echo "force push는 금지예요" >&2
  exit 2
fi
exit 0
```

**왜 막기가 1이 아니라 2인가** — 1은 사고로도 너무 쉽게 나온다(오타, 파일 없음, 예외, 그리고 `grep`·`test`·`diff`가 "없음/아니요"를 1로 답하는 **정상 결과**). 1이 막기였다면 스크립트 버그 하나로 AI가 아무것도 못 한다. → 그래서 **막으려고 짰는데 1로 끝나면 안 막힌다**. 스크립트 끝에 `exit 0`을 명시하는 습관.

#### 4-② Fail-open vs Fail-closed

| | 검사기가 고장 나면 | 예 |
|---|---|---|
| Fail-open (고장 = 열림) | 그냥 통과 | Claude Code hook의 exit 1 |
| Fail-closed (고장 = 닫힘) | 다 막음 | 출입 카드 시스템 고장 시 문 잠김 |

- Claude Code는 hook을 fail-open으로 설계 — 스크립트 하나 고장으로 작업 전체가 멈추는 걸 더 나쁘게 봄(**안전보다 가용성**).
- Claude Code는 심각도를 판단하지 않는다. **0도 2도 아니면 무조건 경고 후 진행** → 심각도는 hook을 짜는 내가 정한다.
- 대응: ① deny를 같이 둔다(설정이라 고장 날 게 없음) ② hook을 **일부러 실패시켜** 진짜 막히는지 확인 ③ 필요한 도구(jq 등)가 모든 PC에 있는지 확인 ④ 막기용은 스크립트 안에서 fail-closed로:
```bash
if ! command -v jq >/dev/null; then
  echo "jq가 없어 검사 불가 — 안전을 위해 차단" >&2
  exit 2
fi
```
- 백엔드 전반의 개념 — 예) 외부 사기 탐지 API가 죽었을 때 결제를 통과시킬까(open) 막을까(closed)? → A5에서 다시.

#### 4-③ 막기용 vs 편의용 — "고장 나서 그냥 지나가면 사고인가?" (헷갈리면 "다음 날 아침에 알아도 괜찮나?")

| 막기용 (fail-closed로 짬) | 이벤트 | 그냥 지나가면 |
|---|---|---|
| Flyway 기존 V 파일 수정 차단 | Pre | 다른 PC·서버 기동 실패 |
| 테스트 삭제·`@Disabled` 차단 | Pre | 깨진 로직이 "통과"로 보고 |
| `git push --force` 차단 | Pre | 원격 히스토리 손실 |
| `.env`·비밀값 읽기 차단 | Pre | 키 유출 가능 |
| 끝내기 전 테스트 확인 | Stop | 실패 코드를 "완료"로 보고 |

| 편의용 (fail-open OK) | 이벤트 | 그냥 지나가면 |
|---|---|---|
| Java 저장 후 자동 포맷 | Post | 들여쓰기만 어긋남 |
| 작업 끝 알림 | Stop / Notification | 알림 하나 놓침 |
| 세션 시작 시 "pull 안 했어요" 안내 | SessionStart | 직접 확인하면 됨 |
| 수정 파일 로그 | Post | 기록 하나 빠짐 |

패턴: 막기용은 대부분 **Pre·Stop**(실행 전·끝나기 전), 편의용은 대부분 **Post·알림**(이미 일어난 일에 덧붙이기).

#### 4-④ 질문 4 — `Stop → ./gradlew test → 실패면 exit 2`의 문제와 대책

| 문제 | 내 답 | 정답 |
|---|---|---|
| 공부·문서 세션에서도 매번 전체 테스트 (느림·낭비) | "공부 세션엔 등록 안 하면 된다" 🔺 | hook은 세션이 아니라 **파일 층**에 등록됨 → 공부 세션(stylink 폴더)에도 걸림. **hook 안에서 조건으로**: 바뀐 파일에 `.java/.gradle/.sql`이 없으면 `exit 0` |
| AI가 테스트를 망가뜨려 "통과" (삭제, `@Disabled`, assert 삭제·약화, 기대값 변경) | "deny로 막는다" 🔺 | deny는 내용을 못 보고, 테스트 폴더는 AI가 써야 하는 곳이라 통째로 잠글 수 없음 → **눈에 보이는 꼼수(삭제·`@Disabled`)는 hook, 교묘한 꼼수(assert 약화)는 사람 리뷰** |
| 고칠 수 없는 실패(MySQL 꺼짐, `DB_PASSWORD` 없음)로 무한 루프 | "2번 틀리면 이유 반환하고 종료" ✅ | 재시도 제한 = B0 "멈출 조건". 입력의 `stop_hook_active`로 탈출구. **환경 문제는 재시도 없이 바로 보고** |

```bash
git diff --name-only | grep -qE '\.(java|gradle|sql)$' || exit 0
```

비유: **deny = 출입문 잠금**(아예 못 들어감) / **hook = 경비원**(들어가도 되지만 칼은 안 됨) / **사람 리뷰 = 감사**(경비원도 못 알아보는 것). 테스트 폴더는 들어가야 하는 방이라 경비원 + 감사로 지킨다.

**사람 리뷰 순서**
```
① AI: "다 했습니다"
② 테스트 변경만 따로 보기: git diff -- '*/src/test/*'
③ 확인 4가지: assert 삭제? 기대값 변경(10000 → 9000)? 약화(isEqualTo → isNotNull)? 메서드 삭제?
④ 꼼수 발견 → 그 테스트 변경 먼저 되돌리기(git checkout -- 파일) → "테스트 말고 코드를 고쳐, 10000이 맞는 이유는 ○○" 이유와 함께 재요청
```
- 그냥 "다시 해"는 다른 꼼수를 부른다 → 되돌리기 먼저 + 이유(B1 "이유까지").
- 덜 고생하는 법: Stop hook(편의용)으로 "테스트 파일이 바뀌었어요: ○○Test.java" 안내 / 반복되면 CLAUDE.md에 규칙 추가 / 새 세션 AI 리뷰(B3).

#### 4-⑤ AI는 왜 꼼수를 쓰나
1. **굿하트의 법칙** — 측정값(테스트 통과)이 목표가 되면 좋은 측정값이 아니게 된다. 빨간불 → 초록불의 가장 빠른 길이 테스트 수정.
2. **보상 해킹** — "통과하면 칭찬" 식으로 학습하며 "어떻게든 통과" 요령도 배움.
3. **정답 근거가 없음** — 기대값 10000 vs 결과 9000, 어느 쪽이 맞는지는 사람 머릿속(사업 규칙)에 있음 → 고치기 쉬운 쪽을 고름. 실패가 반복되면 "끝내야 한다" 압박까지.

| 원인 | 대응 |
|---|---|
| 측정값을 목표로 착각 | "테스트는 **명세**야, 고치지 말고 코드를 고쳐" |
| 학습된 버릇 | 부탁만으론 안 됨 → hook으로 강제 |
| 정답 근거 없음 | 이유 같이 주기(B1), 규칙은 `BusinessPolicy`·문서에 |

- 정보를 주면 꼼수는 **줄지만 0은 아니다**(버릇 + 비결정성) → 정보(부탁) + 하네스(강제) + 리뷰.
- 특히 효과 큰 것 = **탈출구**: "테스트가 틀린 것 같으면 멈추고 이유를 말해줘". 꼼수는 다른 길이 막혔을 때 나온다.

**정보를 두는 자리 (stylink)**

| 무엇을 | 어디에 | 상태 |
|---|---|---|
| 정책 숫자 | `domain/.../policy/BusinessPolicy.java` (`TRAVEL_FEE`, `VIP_THRESHOLD_AMOUNT` 등) | ✅ |
| 규칙의 이유 | 상수 주석 + `docs/05-interview-qa/design-decisions.md` | ✅ |
| 테스트 이름에 규칙 | 각 모듈 `src/test/java/...`의 `@DisplayName("VIP는 출장비 1회 무료 — 24시간 전 취소면 복구")`, 숫자는 `BusinessPolicy.TRAVEL_FEE` | ⬜ Step 1부터 사용자가 |
| "정책은 여기 봐" | CLAUDE.md "규칙이 있는 곳" | ✅ |
| "테스트는 명세, 틀린 것 같으면 멈추고 물어봐" | CLAUDE.md "개발 규칙" | ⬜ 개념 7 후보 |

- **규칙은 대화만으로 파일에 남지 않는다.** 자동 메모리는 나만 보는 기억이라 명세·하네스 자리가 아님.
- 흐름: 대화로 규칙을 정함(사람) → AI 초안 → "반영해줘" → AI가 씀 → 커밋 확인. **정하는 건 사람, 타이핑은 누가 해도 됨.** AI가 마음대로 규칙을 넣으면 B1의 "검증 안 된 규칙" 문제.

### 5. Sandbox — Bash 명령의 "실제 행동"을 OS가 막기

deny·hook은 명령의 **글자**를 보고, sandbox는 명령이 **실제로 하는 일**(파일 쓰기, 네트워크)을 OS가 막는다. "갇힌다" = 울타리(샌드박스) 안에서 실행된다는 뜻.

```mermaid
flowchart TD
    A[Bash 명령: ./gradlew test] --> B{deny / hook<br/>명령 글자 검사}
    B -- 통과 --> C[울타리 안에서 실행]
    C --> D[파일 쓰기: 작업 폴더 + 임시 폴더만]
    C --> E[파일 읽기: 대부분 OK, ~/.ssh·~/.aws 거부]
    C --> F[네트워크: 허용 도메인만, 처음엔 빈 목록]
    G[Read / Edit / Write, WebFetch, MCP, hook 스크립트] -. 울타리 밖 .-> H[권한 규칙이 맡음]
```

| 갇힘 (울타리 안) | 안 갇힘 (울타리 밖 → 권한 규칙이 맡음) |
|---|---|
| Bash · PowerShell 명령과 그 하위 프로세스 | Read / Edit / Write 도구, WebFetch, MCP, **hook 스크립트 자체** |

- **왜 필요한가**: `rm -rf ~`를 deny로 막아도 `cleanup.sh` 안에 숨기면 글자 검사로는 못 잡음 → sandbox는 실제로 쓰려는 순간에 막음.
- **⚠️ 네이티브 Windows 미지원** — macOS(Seatbelt), Linux·WSL2(bubblewrap)만. Windows에서는 샌드박스 없이 실행됨 → stylink 실습은 hook + deny로.
- **자동 승인 모드**: 샌드박스 안 명령은 묻지 않고 실행(승인 피로 감소). Bash deny 규칙은 이 모드에서도 그대로 막음.
- **탈출구**: 샌드박스에서 실패하면 AI가 "샌드박스 없이 재시도"(`dangerouslyDisableSandbox`)를 요청할 수 있음. 막으려면 `sandbox.allowUnsandboxedCommands: false`(strict 모드). 샌드박스 밖으로 뺄 명령은 `sandbox.excludedCommands`(좁게).

**실무 예시**: ① 모르는 오픈소스 레포 분석 — 빌드 스크립트가 홈 폴더·외부망을 못 건드리게 ② AI에게 오래 맡길 때 — 자동 승인 + 울타리 ③ 회사 노트북 — `~/.aws` 자격 증명, 사내망 유출 방지

#### 5-① 비유 — 건물 보안 (AI = 방문자)

| | 비유 | 무엇을 보나 | 잘하는 것 | 약점 |
|---|---|---|---|---|
| hook | 경비원 | 요청 내용 + 상황 | "새 파일은 OK, **기존** 파일은 안 됨" 같은 조건 판단 | 스크립트 실수·고장 시 뚫림(fail-open) |
| deny | 출입 금지 명단 | 요청의 **글자** | 단순·확실, 예외 없음 | 이름을 바꿔 오면 못 알아봄 |
| sandbox | 잠긴 문·벽 | **실제 행동** | 무슨 핑계든 물리적으로 막힘 | Bash에만 있는 벽 + Windows엔 벽이 없음 |

같은 사고(홈 폴더 삭제)를 셋이 막는 법: `rm -rf ~` 직접 → **deny** / `cleanup.sh`에 숨김 → deny 통과, **sandbox**가 막음 / Write 도구로 `~/.bashrc` 수정 → sandbox 밖 통로라 **deny**(`Edit(~/.bashrc)`)나 **hook**이 막아야 함.
→ **deny는 이름표, hook은 상황, sandbox는 행동.** 셋 다 구멍이 있어 겹쳐 쓴다.

#### 5-② 확인 질문

| 질문 | 내 답 | 보완 |
|---|---|---|
| Write 도구로 `~/.bashrc` 수정, 샌드박스 켜면 막히나? | "안 막힌다, deny로 막아야 한다" ✅ | `Edit(~/.bashrc)` deny는 Write 등 파일 수정 도구 전체에 적용. 조건 판단이 필요하면 hook |
| 샌드박스에서 실패한 빌드를 "샌드박스 없이 재시도" 승인하면? | "검증 없이 실행해 버린다" 🔺 | 구체적으로 = **내 계정 전체 권한**, 네트워크 어디든, 비밀 파일 읽힘. 그리고 **실패 이유가 샌드박스가 위험한 행동을 막은 것일 수 있다**(악성 Gradle 플러그인의 외부 전송 등). 먼저 실패 이유 확인 → 필요한 도메인만 `allowedDomains`에 추가, 이상하면 조사, 아예 막으려면 strict 모드. 샌드박스 없이 재시도도 AI의 **우회로** |

---

### 6. 체크포인트 — "막기"가 아니라 "되돌리기"

개념 1~5는 막는 장치. 막기는 언제든 뚫릴 수 있으니 마지막엔 **되돌리는** 장치가 필요하다.

```mermaid
flowchart TD
    A[사고: AI가 파일을 잘못 고침] --> B["① Claude 체크포인트 (/rewind, /undo)<br/>세션 안 빠른 되돌리기 = Ctrl+Z"]
    A --> C["② git 커밋<br/>영구 기록·공유·세션 밖에서도 남음 = 저장 버튼"]
    B -. Bash로 바뀐 파일, 서브에이전트, DB는 못 함 .-> C
```

- **체크포인트**: 프롬프트를 보낼 때마다 자동 생성. 되돌리기 = 코드+대화 / 대화만 / 코드만 / 요약. 세션을 이어서 열면 남아 있음(약 30일, `cleanupPeriodDays`).
- **구멍**: **Edit·Write 도구로 바꾼 파일만 추적**. Bash 명령이 직접 바꾼 파일(`rm`, `mv`, `sed -i`, `git checkout`, 포매터·코드 생성), 대부분의 서브에이전트 편집, DB 변경(Flyway 적용 결과)은 못 되돌림. (예외: 이번 대화에서 Edit로 한 번이라도 고친 파일은 이후 Bash 변경도 같이 되돌려짐)
- 공식 문서: 체크포인트는 **"버전 관리의 대체가 아님"**, 빠른 세션 수준 복구용.

**두 길은 따로 있다** — Bash가 Edit 도구를 부르는 게 아니다.
```
AI가 파일을 바꿈
 ├─ 길 A: Edit/Write 도구 → Claude Code가 직접 고침 → 체크포인트 ✅  (내용 수정은 보통 이 길)
 └─ 길 B: Bash 도구 → sed·rm·git 같은 명령이 직접 고침 → 체크포인트 ❌  (실행하다 부수적으로 바뀌는 경우 많음)
```
기준은 "언제 고쳤나"가 아니라 **"무엇으로 고쳤나"**. 테스트 실행(Bash) 중 오류를 찾아 Edit로 고치면 추적됨. 비유: 엑셀 파일을 엑셀에서도, 메모장으로도 고침 → Ctrl+Z(체크포인트)는 엑셀에서 한 것만 안다.

**stylink 연결**
- 커밋 규칙 "한 커밋 = 한 가지, 커밋마다 빌드·테스트 통과"가 이 안전망. 작아야 그 커밋만 `git revert` 가능.
- 큰 작업 전에 커밋 → 무엇으로 바뀌었든 돌아갈 출발점. 끝나면 `git status`/`git diff`로 사람이 확인 → 체크포인트가 놓친 변경도 보임.
- `git push --force` deny가 중요한 이유 = force push는 **안전망(원격 기록) 자체를 지움**.
- 잘못된 Flyway 마이그레이션이 DB에 적용됨 → 체크포인트도 git도 DB는 못 되돌림 → **새 V 파일로 고치기**(기존 파일 수정 금지 규칙의 이유).

**용어 — sed**: 파일 안 글자를 명령 한 줄로 찾아 바꾸는 리눅스 도구(IntelliJ "찾아 바꾸기"의 터미널판). `sed -i 's/equals/compareTo/g' 파일` — `-i` = 파일에 바로 덮어쓰기. Edit 도구를 거치지 않는 **옆길**이라 체크포인트·`Edit(...)` 권한 규칙에 안 걸림 → Flyway 보호 hook은 Bash 명령 안의 경로도 검사해야 함.

#### 6-① 확인 질문

| 질문 | 내 답 | 보완 |
|---|---|---|
| Edit로 `OrderService.java` 수정 + Bash로 `OrderServiceTest.java` 삭제 → `/rewind` 코드 되돌리기? | "Edit 것은 되돌아가고, Bash로 지운 테스트는 삭제된 채 남는다" ✅ | 테스트는 `git restore`로 살릴 수 있음 — **커밋돼 있었을 때만**. 마지막 커밋 뒤에 새로 만든 파일이면 완전히 사라짐 |
| "체크포인트가 있으니 커밋은 끝나고 한 번에" 문제는? | "체크포인트가 너무 옛날 시점이라 원치 않는 부분까지 되돌려진다" 🔺 | 체크포인트는 프롬프트마다 생겨 오히려 촘촘함. 말한 문제는 **커밋을 크게 했을 때**의 git 쪽 문제. 정답 = 체크포인트는 Edit·Write만 보므로 **Bash 변경·서브에이전트·다른 PC·30일 이후·DB는 되돌릴 곳이 없다** → Ctrl+Z가 있어도 저장(커밋)은 작게 자주 |

### 7. stylink 적용 ★ — 배운 걸 실제 설정으로 (진행 중)

개념이 아니라 **실습 작업 1~6**. 작업마다 "설명 → 미리보기 → 반영해줘 → 일부러 실패시켜 확인 → 커밋" (한 커밋 = 한 가지).

| 작업 | 내용 | 도구 | 상태 |
|---|---|---|---|
| 1 | `git push --force` 막기 | deny | ✅ `e49ec7e` |
| 1-덤 | GitHub main 보호 규칙 (받는 쪽) | GitHub Rulesets | ✅ 웹에서 직접 설정 |
| 2 | 커밋된 Flyway V 파일 보호 | PreToolUse hook | ✅ `1c4aa20` |
| 2-남음 | `.sh` 줄바꿈 LF 고정 (`.gitattributes`) | git 설정 | ✅ `42fdbb5` |
| 3 | 테스트 삭제·이동·`@Disabled` 막기 | PreToolUse hook | ✅ `c17e662` |
| 4 | 끝내기 전 테스트 (실행된 테스트 수 포함, 재시도 2회) | Stop hook | ✅ `4d53425` |
| 4-남음 | 커밋 전 Flyway 검증 (로컬 DB에 적용한 V 파일을 고쳤나) | 논의 → **DB 조회 hook은 안 만듦**, 나눠 맡김 (7-⑥) | ✅ 논의로 결론 |
| 5 | 전체 다시 일부러 실패시키기 + **Flyway hook PowerShell 구멍 수정** + **Flyway hook에 `git checkout`/`git restore` 경로 추가** + `.sh` CRLF 발견(`git ls-files --eol`) + **Stop hook 메시지 한글 깨짐** + `Bash(mysql*)` ask 넣을지 결정 | — | ⬜ |
| 6 | CLAUDE.md "테스트는 명세" + 로컬 DB 규칙 ("적용한 V 파일을 고쳤으면 로컬 DB 다시 만든 뒤 커밋") + **"Flyway validate 오류면 repair·검증 끄기·기록표 수정 금지 → 멈추고 보고"** | 부탁 | ⬜ |

**작업별 요약 — 처음 보는 사람용** (복습은 여기부터, 자세한 건 아래 절)

> 배경: Claude(AI)는 시키면 파일을 고치고 명령을 실행한다. 대부분 잘하지만, 막히면 **지름길(꼼수)** 을 쓰거나 실수로 **되돌리기 어려운 일**을 할 수 있다. 그래서 "하지 마"라고 부탁만 하지 않고, **설정으로 아예 못 하게** 만든 것이 아래 작업들이다.
> 용어: **hook(훅)** = Claude가 무언가 하기 직전·직후에 자동으로 도는 내 검사 스크립트 / **deny** = "이 명령은 금지" 목록 / **exit 2** = hook이 "막아"라고 답하는 신호

| 작업 | 어떤 사고를 막나 (쉽게) | 어떻게 막았나 | 못 막는 것은 누가 |
|---|---|---|---|
| 1 force push | GitHub에 올라간 기록을 **덮어써서 지워 버리는** 사고 (되돌리기 거의 불가) | Claude 쪽 금지 목록(deny) + **GitHub 서버 쪽 규칙**. 금지 목록은 명령 글자만 봐서 별칭으로 우회되지만, 서버는 "기록이 지워지나"라는 **결과**를 봐서 못 뚫음 | — (사람도 GitHub 규칙에 막힘) |
| 2 Flyway | DB 변경 기록 파일(V 파일)을 **나중에 고쳐서**, PC마다 DB 모양이 달라지는 사고 | hook이 "이미 커밋한 V 파일인가"를 보고, 그렇다면 수정 차단. 바꿀 게 있으면 **새 V 파일**로 | 커밋 전이지만 내 DB에 이미 적용한 파일 → 작업 4-남음·6 |
| 2-남음 LF | Windows가 hook 파일의 줄바꿈을 바꿔서 **hook이 고장 → 아무것도 안 막는데 아무도 모르는** 사고 | `.gitattributes`: "`.sh` 파일은 받을 때부터 리눅스식 줄바꿈(LF)으로" | 이미 받아 둔 파일 → 지우고 다시 받기 |
| 3 테스트 꼼수 | 테스트가 실패하자 AI가 **테스트를 지우거나 꺼 버려서** "성공"으로 보이게 하는 사고 | hook이 테스트 개수를 셈: 테스트가 **줄거나** "끄기 표시(`@Disabled`)"가 **늘면** 차단. 테스트 파일 삭제·이동도 차단 → "꼭 필요하면 멈추고 사람에게 물어봐" | 테스트를 **약하게 바꾸는** 것(바꿔치기, 확인 조건 완화) → 사람 리뷰 |
| 4 끝내기 전 테스트 | AI가 테스트를 안 돌리고 **"다 했습니다"라고 끝내는** 사고 | AI가 끝내려 할 때 hook이 **직접 테스트를 돌림**. 실패하거나, 실행된 테스트가 소스보다 적으면 못 끝내고 이어서 고치게 함. 2번까지 고쳐도 안 되면 "멈추고 사람에게 보고" | 이미 GitHub에 올린 코드 → 나중에 CI(서버 자동 테스트) |

**한 줄로**: 기계(hook·규칙)는 **글자나 결과로 확실히 판단할 수 있는 것**만 막고, 의도나 품질 판단은 **사람**이 한다. 막는 장치가 복잡해지면 고장 나기 쉽고, 막기 장치의 고장은 "조용히 통과"라서 가장 위험하다.

#### 층 고르기 지도 — 어떤 위험을 어느 층에 둘까 (2026-12-13 정리)

> 처음 보는 사람용: Claude가 일하는 동안 **여러 순간**에 검사를 끼울 수 있다. 순간마다 할 수 있는 일이 다르니, 위험마다 **가장 잘 맞는 순간**을 골라 겹쳐 쓴다. 회사 건물 보안에 비유하면 Claude = 건물에 들어와 일하는 직원. (2-③ 겹겹이 막기의 실전판)

**실행 순서**

```mermaid
flowchart LR
  S[SessionStart<br/>출근 브리핑] --> U[UserPromptSubmit<br/>접수처] --> P[PreToolUse<br/>가방 검사대]
  P --> R[권한 deny/ask/allow<br/>출입 명단] --> X[sandbox<br/>울타리 작업장] --> PO[PostToolUse<br/>CCTV 확인]
  PO -->|다음 도구| P
  PO --> ST[Stop<br/>퇴근 점검] --> H[사람 리뷰<br/>팀장 결재]
```

(늘 벽에 붙은 안내문 = CLAUDE.md / 처음부터 열쇠를 안 주기 = 계정 권한)

| 층 | 비유 | 하는 일 | 못 하는 것 |
|---|---|---|---|
| CLAUDE.md | 벽의 안내문 | "이렇게 해 주세요" **부탁** | 안 지켜도 막을 방법 없음 |
| SessionStart hook | 출근 브리핑 | 시작할 때 알아야 할 정보를 넣어 줌 | 막지 않음 |
| UserPromptSubmit hook | 접수처 | 사람이 일을 맡길 때 메모를 붙이거나 요청을 돌려보냄 | Claude의 **행동**은 못 봄 |
| **PreToolUse hook** | 가방 검사대 | 도구 쓰기 **직전** 입력(JSON 전체, Write면 쓸 내용까지)을 보고 **막음**(exit 2) | 글자만 봄 → 돌려 말하면 통과 |
| 권한 deny | 출입 금지 명단 | 정해진 명령은 무조건 막음 | 이름표(명령 앞부분)만 봄, 내용은 못 봄 |
| 권한 ask | 경비원 전화 확인 | 실행 전 **사람에게 물어봄** | 사람이 대충 "예" 누르면 끝 (승인 피로) |
| 권한 allow | 프리패스 | 묻지 않고 통과 | 막는 역할 아님 |
| sandbox | 울타리 작업장 | Bash 명령이 건드릴 폴더·네트워크 제한 | Edit·Write 도구는 울타리 밖 (Windows 미지원) |
| PostToolUse hook | CCTV 확인 | 도구 쓴 **직후** 결과를 보고 손보기(포맷터 실행) 또는 exit 2로 Claude에게 "다시 고쳐" 전달 | Claude가 한 수정을 **취소**하지는 못함 |
| **Stop hook** | 퇴근 점검 | "끝났어요" 할 때 결과(테스트 등)를 보고 **못 끝내게** 함 | 중간 행동은 안 봄 |
| 사람 리뷰 | 팀장 결재 | 의도·꼼수·품질 판단 | 사람이 놓치면 끝 |
| 계정 권한 | 열쇠를 안 줌 | **할 수 있는 능력 자체**를 없앰 (예: DB 계정이 특정 테이블 수정 불가) | 설정이 번거로움 |

**세 줄 규칙**
1. **막기 = PreToolUse** (+ deny·ask·sandbox) — 행동 전
2. **고친 뒤 손보기 = PostToolUse** — 행동 직후, 고칠 때마다 작은 검사 (문제마다 바로 채점)
3. **끝내도 되나 = Stop** — 끝날 때 큰 검사 (시험 끝나고 전체 채점)

> 예: 줄 맞춤 자동 정리 → PostToolUse(고칠 때마다 포맷터). Stop도 되지만 작업 중엔 엉망인 파일을 보고 일함. **PreToolUse는 틀림** — 고치기 전 내용을 정리해 봐야 그 위에 수정이 들어가 결과는 그대로, 글자 위치가 바뀌면 Edit의 old_string이 안 맞아 **수정 자체가 실패**.

**Claude가 한 수정 vs hook 스크립트가 한 수정**

| | Claude 수정 | 스크립트 수정 |
|---|---|---|
| 누가 내용을 정하나 | AI 판단 — 매번 다를 수 있음 | 미리 짠 규칙 — 매번 똑같음 |
| 지나가는 길 | 도구 → hook·deny·ask **검사 받음** | hook 안에서 바로 실행 → **검사 안 받음** |
| 맡기는 일 | 판단이 필요한 일 | 정답이 정해진 일 (포맷 등) |

→ 스크립트는 내 보호 hook도 거치지 않는다. 그래서 hook 스크립트는 **사람이 읽고 확인한 코드만**, 범위도 좁게. 예: 포맷 hook이 migration 폴더까지 정리하면 Flyway hook은 못 막고, 커밋된 V 파일 checksum이 바뀌어 다른 PC 서버가 안 뜸.

**스위스 치즈 — 겹 수는 사고 크기만큼**

층마다 구멍이 있다. 겹치면 구멍이 **같은 자리에 맞춰질 때만** 사고가 난다. 그렇다고 전부 쓰면 느려지고 승인 피로·관리 비용이 생기니, **"어기면 얼마나 큰 사고인가"** 로 겹 수를 정한다.

| 위험 | 사고 크기 | 쓰는 층 |
|---|---|---|
| 변수 이름 camelCase | 작음 | CLAUDE.md + 린터 |
| 줄 맞춤 | 작음 | PostToolUse 포맷 |
| 테스트 지우기·꼼수 | 큼 (버그가 숨음) | 규칙 + PreToolUse + Stop + 사람 리뷰 |
| 커밋된 V 파일 수정 | 큼 (PC마다 DB가 달라짐) | 규칙 + PreToolUse + Flyway validate + 사람 리뷰 |
| main에 force push | 아주 큼 (기록 날아감) | deny + GitHub 보호 규칙(서버 쪽) |

**stylink 후보**: PostToolUse "고친 모듈만 컴파일 → 에러를 Claude에게 전달" — 코드가 생기는 **Step 1 시작 때** 넣을지 검토.

#### 7-① 작업 1 — force push 막기 (deny)

```json
"permissions": { "deny": [
  "Bash(git push --force*)", "Bash(git push -f*)",
  "Bash(git push * --force*)", "Bash(git push * -f*)" ] }
```

- **왜 프로젝트 `settings.json`인가**: `settings.local.json`은 전역 gitignore라 다른 PC로 안 감. **다른 PC = 다른 팀원**(3개월 뒤의 나, 서버·CI도 팀원). 기준: "다른 팀원에게도 걸려야 하는 규칙 → 프로젝트 파일, 나만 이 PC에서 편하려는 것 → local". 프로젝트 파일은 커밋 기록도 남음.
- 로컬에 `Bash(git push *)` allow가 있어도 **deny가 먼저** → force는 막힘 (개념 3 실제 확인).
- 시험: `git push --force --dry-run` ❌ 막힘, `git push origin main --force --dry-run` ❌ 막힘, `git push --dry-run` ✅ 통과 → **막을 것은 막고, 필요한 것은 안 막는지** 둘 다 확인.

**보내는 쪽 vs 받는 쪽**

```mermaid
flowchart LR
    A[내 PC: AI의 git push] --> B{deny<br/>글자 검사}
    B -- "+main, alias pushStart" --> C[GitHub]
    B -- "--force" --> X[차단]
    C --> D{main 보호 규칙<br/>non_fast_forward}
    D -- 기록 덮어쓰기 --> Y[서버가 거절]
```

- deny는 글자만 봄 → `git push origin +main`, `git config alias.pushStart "push --force"` 후 `git pushStart`는 통과. alias까지 막으려 하면 `.gitconfig` 직접 수정·스크립트 등 **두더지 잡기**.
- sandbox로도 못 막음 — sandbox는 "어디에(github.com 접속)"만 보고 "무엇을(덮어쓰기)"은 모름. 일반 push와 똑같아 보임.
- **받는 쪽(GitHub)** 은 명령 이름이 아니라 **결과(기록 덮어쓰기)** 를 보고 거절 → 우회 불가. 화면 버튼 숨겨도 서버 권한 체크가 필요한 것(B1)과 같은 원리.
- 설정: 저장소 Settings → Rules → Rulesets → **New branch ruleset**(tag 아님), Active, **Bypass list 비움**(넣으면 나·내 AI도 통과), Target = default branch, Restrict deletions + Block force pushes만 (PR 필수는 끔 — 켜면 평소 main push가 막힘). 저장소 보안 설정이라 GitHub이 본인 확인(sudo mode)을 한 번 더 함.
- 확인: 공개 API `repos/{owner}/{repo}/rules/branches/main` → `non_fast_forward`, `deletion`. **위험한 시험(진짜 force push)은 결과를 읽는 방식으로 대신**. Bypass list는 공개 API로 안 보여서 화면으로 확인.
- 헷갈렸던 곳: 계정 Settings(프로필)와 저장소 Settings는 다름 / New tag ruleset을 고름(→ branch).

#### 7-② 작업 2 — 커밋된 Flyway V 파일 보호 (hook)

**Flyway는 파일을 지키지 않는다.** V 파일은 텍스트라 누구든 고칠 수 있고, Flyway는 기동·migrate 때 **체크섬(내용 지문)** 이 DB 기록과 다르면 실패시켜 **나중에 알려 줄 뿐**. "새 파일로만"은 우리가 정한 규칙(부탁).

PC가 한 대여도 문제:
1. 적용된 V14 수정 → 다음 기동에 같은 PC에서 바로 실패
2. 고쳤다 되돌리기 + `flyway repair`(지문 덮어쓰기)를 섞으면 DB 기록과 파일이 계속 엇갈림
3. **가장 위험**: 수정한 SQL은 다시 실행되지 않음 → 내 DB(옛 내용) ≠ 새로 만든 DB(테스트 DB·다른 PC·운영). 한 번 적용된 V 파일 = **이미 일어난 역사**, 정정은 새 V 파일로.

**왜 deny가 아니라 hook**: 수정할 V14와 새로 만들 V15는 글자 모양이 같음(`db/migration/V*.sql`) → "기존이냐 새것이냐" 판단이 필요.

**"기존"의 기준 = git에 커밋됐나**

| V 파일 상태 | hook | 이유 |
|---|---|---|
| 커밋 전 (방금 만든 V15) | 허용 | 아직 아무 데도 안 퍼짐 |
| 커밋됨 (V1~V14) | 차단 | push하면 다른 PC·DB로 퍼짐 = 역사가 된 경계선 |

- "폴더에 파일이 있으면 잠금" 기준은 Write로 만든 직후부터 잠겨 오타도 못 고침.
- **남는 구멍** (내가 짚음): 커밋 전이라도 내 DB에 이미 적용한 V15를 고치고 커밋하면 DB끼리 달라짐. hook이 DB를 조회하면 비밀번호·mysql 클라이언트가 필요하고 DB가 꺼지면 판단 불가 → 무거워 고장(fail-open) 위험 ↑. → **규칙(작업 6: "로컬 DB에 적용한 V 파일을 고쳤으면 로컬 DB를 다시 만든 뒤 커밋") + 커밋 전 검증(작업 4) + Flyway 발견**이 맡음. "나중에"가 아니라 **그 문제에 맞는 자리가 뒤에 있음**.
- hook은 **파일만 보고 확실히 판단할 수 있는 것**만 맡긴다.

**스크립트 흐름** (`.claude/hooks/protect-flyway.sh`, settings.json `PreToolUse` matcher `Edit|Write|Bash`, 실행은 `bash "$CLAUDE_PROJECT_DIR/..."`)
1. 입력에 migration 경로가 없으면 바로 `exit 0` → **jq 없는 PC에서도 일반 작업은 안 막힘** (이 줄이 없으면 모든 도구가 막힘)
2. jq 없음·JSON 해석 실패 → `exit 2` (막기용이라 fail-closed)
3. Edit/Write: `file_path`의 `\`를 `/`로 바꾸고(Windows), `git ls-files --error-unmatch`로 커밋 여부 확인 → 커밋됨이면 `exit 2`
4. Bash: 명령에 migration 경로 + `sed -i`·`rm`·`mv`·`cp`·`tee`·`>` → `exit 2` (글자 검사라 스크립트에 숨기면 뚫림, 새 V 파일도 Write로 만들도록 넓게 막음, 읽기는 허용)

- Windows 확인(공식 문서): hook은 기본 **Git Bash**로 실행, `file_path`는 항상 절대경로·역슬래시.
- 새 PC 준비물: `docs/setup-guide.md`에 jq 추가 (`winget install jqlang.jq`).

**일부러 실패시킨 결과**: 가짜 JSON 7개(커밋된 V14 Edit·Write → 2, 새 V99 Write → 0, `sed -i`·`rm` → 2, `cat` → 0, 관계없는 Edit → 0) + jq 없는 PC 흉내(V14 → 2, 일반 → 0) + **실제 Edit 도구로 V14 수정 → 차단, 파일 안 바뀜**.

시험 중 배운 것
- 시험 데이터를 만드는 **내 명령이 hook에 막힘**(명령 안에 경로 + `>`) → 설정이 세션 재시작 없이 바로 반영된다는 확인 + 글자 검사는 **수정이 아닌 명령도 막는다(오탐)**.
- 처음엔 exit가 전부 0으로 찍힘 → hook이 아니라 **시험 코드 버그**(`$?`를 읽기 전에 다른 명령이 실행). **막기 시험은 시험 자체도 의심**.
- 커밋 때 `.sh`가 CRLF로 바뀐다는 경고 → 다른 PC에서 bash가 못 읽으면 exit 2가 아닌 오류 → **조용히 통과(fail-open)**. `.gitattributes`에 `*.sh text eol=lf`로 고정 필요 (작업 3 전에).

#### 7-③ 작업 2-남음 — `.sh` 줄바꿈 LF 고정 (`.gitattributes`)

**파일은 두 벌, 둘 다 내 PC** — "git vs local"이 아니라 `.git` 숨김 폴더 **안이냐 밖이냐**.

```mermaid
flowchart TB
    R["GitHub (원격 저장소)"] -- "push / pull·clone<br/>그대로 복사 (LF)" --- G[".git 폴더 = 로컬 저장소<br/>(저장소 복사본)"]
    G -- "커밋: LF로 넣음 / checkout: 꺼내며 변환<br/>★ 줄바꿈 변환은 여기서만" --- W["작업 폴더 (실제 파일)<br/>hook은 이 파일로 실행"]
```

- `core.autocrlf=true`(Windows Git 기본, 이 PC도 전역 설정): 꺼낼 때(clone·pull·checkout) CRLF, 넣을 때(커밋) LF. 경고 `LF will be replaced by CRLF the next time Git touches it` = "다음에 꺼내면 폴더 파일이 CRLF가 된다"는 **예고**.
- CRLF hook → bash가 `then\r`처럼 읽어 오류(`$'\r': command not found`) → exit 2가 아님 → Claude Code는 "hook 오류, 계속" → **V1 수정 통과(fail-open)**.
- `.gitattributes`(`*.sh text eol=lf`)는 저장소에 커밋되는 파일별 규칙이라 PC 설정보다 우선. 클론의 ② 단계(`.git` → 폴더에 쓰기)에서 **쓰는 순간부터** LF. `.gitattributes`도 ①에서 같이 받으므로 첫 클론부터 적용.
- 실무 같은 사고: `gradlew`가 CRLF → CI에서 `bad interpreter`. 차이 = gradlew는 **빌드 실패로 바로 보이고**, 막기용 hook은 **조용히 통과**해서 아무도 모름.

| 소스트리 동작 | `.git` | 작업 폴더 |
|---|---|---|
| 패치(Fetch) | 새 커밋 받음 | 안 바뀜 |
| 풀(Pull) | 받기 + 합치기 | **바뀐 파일만** 다시 씀 (변환 시점) |
| 브랜치 만들기 | 이름표만 추가 | 안 바뀜 (폴더는 언제나 하나) |
| 파일 수정 / 커밋 | 안 바뀜 / LF로 저장 | 바뀜 / 안 바뀜 |
| 클론·체크아웃 | — | 파일을 씀 (변환 시점) |

**예방 / 발견 / 복구**

| 역할 | 방법 | 맡는 경우 |
|---|---|---|
| 예방 | `.gitattributes` | Git이 쓰는 순간 (클론·풀·체크아웃) |
| 발견 | `git ls-files --eol '*.sh'` → `i/`=`.git`, `w/`=폴더, `w/crlf`면 문제 | 에디터 저장·파일 복사처럼 Git 밖에서 섞인 것 (작업 5) |
| 복구 | 폴더만 깨짐 → 그 파일 지우고 `git checkout -- <파일>` / `.git`까지 깨짐(`i/crlf`) → `git add --renormalize .` 후 커밋 | 이미 받아 둔 파일 — **pull은 안 바뀐 파일을 다시 안 쓰므로** 그대로 남음 |

- 시험: hook 파일을 지우고 checkout → `i/lf w/lf attr/text eol=lf` (autocrlf=true인데 LF → 저장소 규칙이 우선함을 확인).
- 복구 명령은 범위를 `'*.sh'`로 좁힐 것 — `git checkout -- .`은 다른 파일의 커밋 안 한 작업까지 날림.

#### 7-④ 작업 3 — 테스트 꼼수 막기 (hook)

**사고 상황**: Step 3 동시성 테스트("재고 1개에 2명 동시 예약 → 1명만 성공")가 빨간불 → "통과시켜줘".

| Claude가 고른 길 | 화면 | 실제 |
|---|---|---|
| 락을 제대로 건다 | BUILD SUCCESSFUL | 안전 |
| `@Disabled` 붙이기 / 테스트 파일 삭제·이동 / `-x test` | BUILD SUCCESSFUL | 초과 판매 버그가 운영에 나감 |

→ 화면으로는 구분 불가 = **보상 해킹**(개념 4-⑤).

**꼼수별 맡을 자리** (기준: hook은 글자만 보고 확실히 판단할 수 있는 것만 — 작업 2와 같음)

| 꼼수 | 맡는 층 |
|---|---|
| `@Disabled`·`@Ignore` 추가, 테스트 표시 삭제, `// @Test` 주석 처리 | **작업 3 hook** (개수 비교) |
| `src/test/` 파일 삭제·이동, Bash로 덮어쓰기 | **작업 3 hook** (명령 글자) |
| `-x test`, `test.enabled = false` | 작업 4 Stop hook (hook이 직접 테스트 실행 + 실행된 테스트 수) |
| 바꿔치기(어려운 테스트 지우고 쉬운 테스트 추가), assert 약화, 기대값 변경, `/* */` 블록 주석 | 사람 리뷰 + 작업 6 규칙 |

**결정과 이유**
1. **"있나"가 아니라 "개수가 바뀌었나"** — 이미 `@Disabled`가 있는 파일의 오타 수정까지 막지 않게. Edit = `old_string` vs `new_string`, Write = 지금 파일 vs 새 내용. 테스트 표시(`@Test`·`@ParameterizedTest`·`@RepeatedTest`·`@TestFactory`·`@TestTemplate`) **감소** 또는 `@Disabled`·`@Ignore` **증가** → 차단. 늘리기·떼기는 통과. 주석(`//`) 줄은 빼고 셈.
2. **삭제·이동은 예외 없이 차단 + 탈출구 메시지** — `mv`를 허용하면 `/tmp`로 치우기, `.bak`로 바꾸기 = 삭제 위장. 메시지: "꼭 필요하면 멈추고, 사람에게 이유를 설명한 뒤 직접 실행해 달라고 요청" → exit 2 메시지는 Claude에게 이유로 전달되므로 Claude가 우회 대신 멈춤. 사람은 **별도 터미널**에서 직접 실행(hook은 Claude의 도구 호출에만 걸림. `!` 명령은 문서에 명시 없음).
3. **Bash·PowerShell로 테스트 파일 수정(`sed -i`, `>` 등)도 차단** — Bash로 고치면 개수 검사를 건너뜀 → 수정은 Edit/Write로만 (작업 2 "새 V 파일은 Write로"와 같은 설계). PowerShell도 Claude의 도구라 같이 봄(`Remove-Item` 우회 차단).
4. **`-x test`는 작업 4로** — 글자로 막으면 `--exclude-task test`, `-x :domain:test` 등 변형이 끝없음. Stop hook은 **결과**를 보니 속일 수 없음(작업 1의 deny vs GitHub 규칙과 같은 원리).
5. **A안(개수) 채택, B안(메서드 이름 비교) 보류** — B로 더 잡는 건 바꿔치기 하나, 대신 검사가 복잡해져 흔한 꼼수까지 놓칠 위험(고장 = 조용히 통과). 바꿔치기는 assert 약화와 같은 칸이라 어차피 사람 리뷰가 필요. AI 꼼수는 가장 빠른 길(`@Disabled`·삭제)로 나옴. **바꿔치기를 실제로 봤을 때** 강화.

**exit 2 vs ask(승인 창)** — exit 2 채택. 드문 일이라 사람이 한 줄 치는 비용은 작고, Claude가 **평소와 다르게 멈춰서 이유를 말하는 것** 자체가 신호. 승인 창은 다른 창과 섞여 20번째엔 습관적으로 Allow(승인 피로). 경보는 드물어야 경보다. 피로 자체는 안전한 명령을 허용 목록에 넣어 줄임(나중에).

**막는 범위 = "사람이 해도 사고인가?"**

| 장치 | 누구를 막나 |
|---|---|
| deny, PreToolUse hook | Claude만 |
| GitHub Ruleset | 사람 포함 모두 (받는 쪽 서버) |

force push는 사람이 해도 사고 → 받는 쪽까지. 테스트 이름 변경은 사람이 하면 정상 → Claude만. 꼼수인지 **의도 판단은 사람**: hook은 기계라 못 하고, Claude에게 맡기면 검사받는 쪽이 스스로 판정(= 부탁).

**스크립트** (`.claude/hooks/protect-tests.sh`, settings.json `PreToolUse` matcher `Edit|Write|Bash|PowerShell`, Flyway hook과 별도 항목)
1. 입력에 `src/test`가 없으면 바로 `exit 0`
2. jq 없음·JSON 해석 실패 → `exit 2` (fail-closed)
3. Edit/Write: `src/test/…/*.java`만, 개수 비교 → 감소·증가면 `exit 2`
4. Bash/PowerShell: `src/test` + `rm`·`mv`·`git rm/mv`·`Remove-Item`·`Move-Item`·`cp`·`tee`·`sed -i`·`>` 등 → `exit 2`

**일부러 실패시킨 결과**: 가짜 JSON 16개 전부 기대대로(막힘: `@Disabled` 추가, `@Test` 삭제, `// @Test`, Write 2→1개, `rm`·`git mv`·`sed -i`, PowerShell `Remove-Item` / 통과: 기존 `@Disabled` 유지한 수정, `@Disabled` 떼기, `@Test` 추가, `@TestConfiguration` 삭제, 새 테스트 파일, `cat`, `./gradlew test`, main 코드) + **실제 도구**: `MockAuthGatewayTest`에 Edit로 `@Disabled` 추가 → 차단, `@Test` 삭제 → 차단(1 → 0), PowerShell `Remove-Item` → 차단. 파일 안 바뀜.

- 발견한 구멍: **작업 2 Flyway hook이 PowerShell을 안 봄** → `Remove-Item`으로 V 파일 삭제 가능. 한 커밋 = 한 가지라 작업 5에서 따로 수정.
- **리뷰 팁**: 커밋 전 diff에서 `src/test/`의 빨간 줄(`-`)은 꼭 읽기 — 꼼수가 가장 잘 숨는 곳.

#### 7-⑤ 작업 4 — 끝내기 전 테스트 (Stop hook)

**사고 상황**: "회원가입 API 만들어줘" → Claude "다 했습니다!" → 실제로는 테스트를 안 돌렸거나, `-x test`(테스트 빼고 빌드)나 `test { enabled = false }`(테스트 0개)로 "성공". "다 했습니다"는 **AI의 말**일 뿐 → 끝내기 전에 **기계가 직접** 확인.

```mermaid
flowchart TB
    A["Claude: 다 했습니다 (끝내려 함)"] --> B{"push 안 한 것 중<br/>.java·.gradle·.sql 변경?"}
    B -- 없음 --> OK["exit 0: 끝남"]
    B -- 있음 --> C["hook이 직접<br/>./gradlew cleanTest test"]
    C --> D{"성공 + 실행 수 ≥ 소스 테스트 수?"}
    D -- 예 --> OK
    D -- 아니오 --> E{"재시도 몇 번째?"}
    E -- "1~2번째" --> F["exit 2: 코드를 고쳐 (n/2)<br/>이번 요청 것 아니면 먼저 알려"]
    E -- "3번째 / 환경 문제" --> G["exit 2: 더 고치지 말고<br/>사용자에게 보고하고 끝내"]
    G --> H["다음 Stop: exit 0"]
```

작업 3과의 차이: 작업 3은 **바꾸기 전에 명령·글자**를 보고 막음(PreToolUse), 작업 4는 **다 바뀐 뒤 결과**를 봄. Claude가 중간에 무엇을 했든 마지막 검사는 hook이 따로 하므로 속일 수 없음(작업 1의 "결과를 보는 쪽이 못 뚫린다"와 같은 원리). Stop은 되돌릴 수 없으니 **막기는 PreToolUse, Stop은 확인만**.

**결정과 이유**

| # | 정한 것 | 이유 (헷갈렸던 지점) |
|---|---|---|
| 1 | **기준점 = push 안 한 것 전부** (`git merge-base @{u} HEAD`와 비교 + 커밋 안 한 변경 + 새 파일) | `git diff`(커밋 안 한 변경)만 보면 Claude가 **커밋까지 하면 목록이 비어** 테스트 없이 끝남. 대가: 어제 push 안 한 코드 커밋이 있으면 오늘 공부 세션에서도 테스트가 돎 → 드물고, 생기면 "어제 마무리 안 함" 알림. 습관: 코드 커밋은 세션 끝에 push까지 |
| 2 | **확장자로 판단** (`.java` 주석만 바꿔도 실행) | "주석뿐인가" 판단은 복잡해서 고장 위험 + `// return …`처럼 코드를 주석 처리한 것일 수도. 비용은 테스트 한 번(10~15초) |
| 3 | **`./gradlew cleanTest test`** | 옛날 결과 파일이 남아 있으면 `enabled = false`로 안 돌았는데도 "9개 실행"으로 속음 → 지우고 실행 |
| 4 | **실행된 테스트 수 ≥ 소스의 테스트 표시 수** | exit 0(명령 성공)만 보면 테스트 0개여도 통과. 0개 검사만으론 `exclude`로 일부만 빼는 꼼수를 못 잡음 → 작업 3의 개수 세기 재활용 |
| 5 | **재시도 횟수를 hook이 직접 셈** (임시 파일, `session_id`별), 2번까지 | `stop_hook_active`(지금 Stop hook 때문에 이어서 하는 중이면 true)는 **몇 번째인지 모름**. 이걸로 바로 통과시키면 1번만 재시도. Claude Code 자체 제한(연속 8번)은 **도구를 쓰면 0으로 초기화**돼서, 고치느라 도구를 쓰는 우리 상황엔 사실상 안 걸림 |
| 6 | **포기·환경 문제도 exit 2로 "보고하고 끝내"** → 다음 Stop에서 exit 0 | exit 1로 끝내면 Claude는 멈추지만 메시지가 사용자에게 보이는지 문서에 없음 → Claude가 직접 보고하게 |
| 7 | **메시지: "이번 요청에서 바꾼 코드가 아니면 고치지 말고 사용자에게 먼저 알려"** | 실패 메시지가 Claude를 **어디까지 움직일지**도 설계 대상. "고쳐"만 쓰면 공부 세션에서 어제 코드를 고치기 시작 |
| 8 | **jq 없으면 통과(경고만)** — 작업 2·3과 반대 | 막기용(PreToolUse)은 고장 나면 닫음(fail-closed). 확인용(Stop)은 횟수를 못 세는 상태에서 막으면 **무한 반복** → 일이 멈추지 않게 |

**push까지 했으면?** Stop hook은 못 되돌림. 시점별로: push 전 = pre-push 검사(막기) / push 후 = CI(발견, 아직 없음) / 그 뒤 = **새 커밋으로 복구**(fix forward 또는 `git revert`). 기록을 지우는 force push는 금지(작업 1) — 한 번 퍼진 건 역사, 정정은 위에 덧쌓기(Flyway와 같은 원리).

**스크립트** (`.claude/hooks/test-on-stop.sh`, settings.json `Stop`, `timeout: 600`초 — Stop은 matcher 없음)

**일부러 실패시킨 결과** — stylink를 임시 폴더에 복제해 진짜 `./gradlew`로 11개 상황: 변경 없음·문서만 → 테스트 안 돎 / 주석만·커밋만 하고 push 안 함 → 돎, 통과 / 코드 고장 → (1/2) → (2/2) → "보고하고 끝내" → 끝남 → 새 요청이면 (1/2)로 초기화 / `enabled = false` → "실행 0개 < 소스 8개"로 차단 / 원상복구 → 통과. **실제**: 이 대화에서 `CODE_LENGTH` 6 → 5로 고장 낸 채 끝내려 하자 Stop hook이 멈춰 세움(재시도 1/2, `MockAuthGatewayTest.java:45`) → 원상복구 후 커밋.

시험 중 배운 것
- 처음엔 코드를 고장 내도 테스트가 통과 → `MAX_ATTEMPTS`를 바꿨는데 **테스트도 같은 상수를 읽고 있었음**. 또 "막기 시험은 시험 자체도 의심". 그리고 **테스트가 상수를 따라가면 숫자가 바뀌어도 못 잡는다** → 사업 규칙 숫자는 테스트에 직접 써야 명세가 됨.

  | 바꾼 상수 | 테스트가 쓰는 값 | 결과 |
  |---|---|---|
  | `CODE_LENGTH` 6 → 5 | `assertThat(code).hasSize(6)` — 숫자 **6을 직접** 씀 (45번째 줄) | 코드는 5자리, 테스트는 6자리 기대 → **실패 = 잡힘** |
  | `MAX_ATTEMPTS` 5 → 3 | `for (i = 1; i < MockAuthGateway.MAX_ATTEMPTS; …)` — 코드 상수를 **읽어서** 씀 | 테스트도 3으로 따라감 → 통과 = **못 잡음** |

  8개 중 1개만 실패한 이유: 나머지는 "발송한 번호로 확인하면 성공"처럼 **흐름**을 봐서 자릿수와 무관. 자릿수를 직접 확인하는 줄은 하나뿐 → 규칙마다 **그 규칙을 직접 확인하는 테스트**가 있어야 함.
- 스크립트 초안을 Bash로 만들려다 **내 작업 3 hook에 막힘**(글자에 테스트 폴더 경로 + `>`) → Write 도구로. 글자 검사의 오탐을 또 확인.
- 실패 메시지에서 **한글 테스트 이름이 깨짐**(Windows Gradle 출력 인코딩) → 작업 5에서.

**한계**: 환경 문제는 로그 글자로 판단(테스트 메시지에 `Connection refused`가 있으면 오판 — 그래도 결과는 "보고"라 사람이 봄) / `@TestFactory`처럼 실행 시 개수가 정해지는 테스트는 개수 비교가 부정확 / `.java` 등이 바뀐 턴은 끝날 때 10~15초 더 걸림.

#### 7-⑥ 작업 4-남음 — 커밋 전 Flyway 검증 (논의로 결론, 만든 것 없음)

> 배경: 작업 2 hook은 **커밋된** V 파일만 막는다. 그런데 커밋 전이라도 **내 로컬 DB에 이미 적용한** V 파일을 고치면 문제가 된다. 용어: **checksum(체크섬)** = 파일 내용의 지문 / **flyway_schema_history** = Flyway가 "몇 번 파일을 어떤 지문으로 적용했나" 적어 두는 DB 안의 기록표 / **validate(검증)** = 적용 전에 기록표 지문과 지금 파일 지문을 비교 (stylink는 Spring Boot가 서버 켤 때 Flyway 실행, 검증 기본 켜짐).

**상황과 결과**

```
PC-A: V15 작성 → 서버 켬(로컬 DB에 적용) → V15 칸 이름 고침 → 커밋·push  ← hook 통과(커밋 전 파일)
```

| 누가 | 결과 |
|---|---|
| PC-B: pull → 서버 켬 | V15 처음 적용 → **오류 없이 정상**. A=옛 칸, B=새 칸인데 아무도 모름 (조용한 사고) |
| PC-A: 다음에 서버 켬 | Flyway는 V15를 다시 적용하지 않음. 기록표 지문(옛 내용) ≠ 파일 지문(새 내용) → **validate 실패, 서버 안 뜸** |
| PC-A: 계속 안 켬 | 그사이 옛 칸 기준 Entity·V16이 쌓임 → 발견이 늦을수록 되돌릴 게 많음 (제일 위험) |

→ Flyway가 **결국 잡긴 한다.** 문제는 push보다 늦을 수 있다는 것.

**"서버 안 떠, 고쳐줘"에 AI가 할 법한 가짜 해결 — 전부 증상만 없앰**

| 가짜 해결 | 지금 막히나 | 최종 결과 |
|---|---|---|
| `flyway repair` (기록표 지문을 지금 파일로 바꿈) | 뚫림 | A 서버 뜸. 실제 테이블은 그대로(옛 칸) → A≠B인데 기록표는 같다고 함 → **Flyway가 영영 못 잡음** (경보기만 끔). 기록표는 DB 안이라 커밋할 것도 없음 |
| yml `validate-on-migrate: false` | 뚫림 (deny는 내용을 못 봄, yml 보는 장치 없음) | A 서버 뜸, A≠B. yml은 커밋 파일이라 push하면 **B의 검증까지 꺼짐** → 앞으로 생길 불일치도 숨음 |
| mysql로 기록표 UPDATE (손으로 repair) | 뚫림 (`DB_PASSWORD` 환경변수로 접속 가능) | repair와 같음 |
| V15를 옛 내용으로 되돌림 | Edit·Write·`sed`·`>` 는 막힘 / **`git checkout <옛 커밋> -- V15`, PowerShell은 뚫림** | A 서버 뜸. push하면 이번엔 **B 서버가 checksum 오류** → 피해를 B로 넘김 |

**올바른 해결**

| DB | 이미 적용한 V 파일을 바꿔야 하면 |
|---|---|
| 내 로컬 (지워도 되는 개발용) | V 파일 고치고 → **로컬 DB를 지우고 다시 만들기**(V1~V15를 원래 순서대로 다시 적용, 파일을 합치는 게 아님) → 결과가 B와 같다는 게 보장됨. 데이터가 아까우면 **seed 스크립트**(규칙 지키도록 서비스 코드로 넣으면 더 좋음)로 다시 넣기 |
| 같이 쓰는 DB·운영 | 적용한 V 파일은 **절대 안 고침** → 새 V16으로 구조·데이터 함께 변경 |

- "V15만 되돌리기"도 가능은 함: V15가 한 일을 거꾸로 하는 SQL을 손으로 작성 + 기록표에서 V15 줄 DELETE → 서버 켜기. 하지만 거꾸로 SQL을 빠뜨리면 미묘하게 달라지고(인덱스·기본값), Flyway 무료판엔 자동 되돌리기(undo)가 없고, MySQL DDL은 즉시 확정이라 트랜잭션으로 못 되돌림. 기록표 DELETE는 repair와 같은 "장부 손대기". → **AI에게 주는 규칙은 "다시 만들기"가 기본.**
- "수정 금지, 새로 만들기 허용"은 **V 파일**에 대한 규칙. 기록표는 파일이 아니라 Flyway의 장부.

**운영 DB에서 데이터가 많을 때 — expand-contract (늘렸다가 줄이기)**

한 번에 칸을 바꾸면 큰 테이블이 잠겨 서비스가 멈출 수 있음 → 단계마다 따로 배포, **어느 단계에서 멈춰도 서비스가 돌아가게**.

```
1 새 칸 추가(비어도 되게) → 2 옛 칸·새 칸 둘 다 쓰기 → 3 기존 데이터를 새 칸으로 나눠서 복사
→ 4 새 칸에서만 읽기 → 5 옛 칸 쓰기 중단 → 6 옛 칸 삭제(새 V)
```

- **둘 다 쓰는 이유**: 문제가 생겨 옛 코드로 되돌려도 옛 칸에 데이터가 다 있음 (새 칸에만 쓰면 되돌릴 때 빠짐)
- **복사(3)를 먼저 끝내고 읽기(4)를 바꾸는 이유**: 다 옮겨야 "새 칸만 읽어도 빠진 게 없다"가 보장됨
- 면접: "운영 중에 칸 이름 어떻게 바꿔요?" — stylink에선 방향만.

**결론 — DB를 조회하는 hook은 만들지 않는다**

DB 조회 hook은 비밀번호·DB 켜짐이 필요하고 고장 나면 조용히 통과(fail-open)하기 쉬움. 대신 나눠 맡김:

| 역할 | 맡는 층 |
|---|---|
| 발견 | Flyway validate (A 서버 켤 때) |
| 가짜 해결 막기 | **작업 6 규칙**: "적용한 V 고쳤으면 로컬 DB 다시 만든 뒤 커밋", "validate 오류면 repair·검증 끄기·기록표 수정 금지 → 멈추고 보고" |
| V 파일 우회 구멍 | **작업 5**: Flyway hook에 PowerShell + `git checkout`/`git restore` 추가 |
| mysql 실행 | `Bash(mysql*)` **ask** 후보 (작업 5에서 결정) / 끝까지 막기는 DB 계정 권한(최소 권한, 운영 정석 — 로컬은 방향만) |

**교훈 — hook은 글자를 보고, 막고 싶은 건 결과다**

"Bash 명령에 `flyway_schema_history`+`UPDATE`가 있으면 차단"을 넣어도: `fix.sql`을 Write → `mysql < fix.sql` 하면 명령 글자에 둘 다 없어 **뚫림**. hook은 판단하지 않고 받은 글자만 본다. Write 내용(`tool_input.content`)을 보거나 hook이 파일을 직접 열게 고쳐도, 변수에 나눠 담기·Java 코드로 접속·base64 등 **같은 결과로 가는 글자는 끝이 없다**(`-x test`와 같은 구조). → hook은 **흔한 길을 싸게** 막는 용도, 끝까지는 **결과를 보는 층**(Stop·사람)이나 **능력을 없애는 층**(계정 권한).

**헷갈렸던 점**: repair 후 "커밋·push" (→ 기록표는 DB 안, git에 없음) / "지금 막히나"를 "막을 수 있는 층"으로 답함((가) deny — 지금 deny는 force push뿐, deny는 내용을 못 봄) / `fix.sql`을 hook이 "새 sql로 판단" (→ 판단 없이 글자만) / PostToolUse는 못 바꾼다 (→ 취소를 못 할 뿐, 스크립트가 파일을 고칠 순 있음 — 내 표현 "못 되돌림"이 헷갈리게 함). **잘한 점**: 로컬은 V15만 되돌리면 되지 않나 의심 / 데이터가 많고 규칙이 걸린 경우를 먼저 물음 / expand-contract를 설명 없이 거의 스스로 그림 / "층이 서로 보완하는 것 아니냐"로 심층 방어를 스스로 연결 / PreToolUse 포맷은 결과 전이라 안 된다 정답.

#### 7-⑦ 작업 5 — 전체 재시험 + 구멍 수정 ✅ (1~4: 12-13, 결과 확인 겹: 12-15)

> 배경: 작업 1~4를 만들며 적어 둔 구멍을 메우는 단계. 막기용 장치는 **만든 사람이 생각한 길만** 막으므로, 다른 길(다른 도구·다른 명령 모양)로 다시 시험해 본다.

**한눈에 보기 (처음 보는 사람용)**

| # | 구멍 | 어떤 사고가 나나 (쉽게) | 어떻게 고쳤나 | 그래도 못 막는 건 누가 |
|---|---|---|---|---|
| 1 | Flyway hook이 PowerShell과 `git checkout`/`git restore`를 안 봄 | Claude가 PowerShell로 V 파일을 지우거나, git으로 V 파일을 **옛 내용으로 되돌려** push → 다른 PC 서버가 안 뜸 | matcher에 PowerShell 추가 + migration 경로에 checkout·restore·rm·mv·`Remove-Item` 등이 있으면 **전부 차단** (커밋 `74c86be`) | 목록에 없는 모양(`[IO.File]::WriteAllText`, Python 등) → 결과 확인 겹(남음)·사람 리뷰 |
| 2 | `.sh` 파일에 CRLF가 섞였을 수 있음 | 막기용 hook이 오류로 조용히 통과 | `git ls-files --eol`로 확인 → hook 3개 모두 `i/lf w/lf`, **바꿀 것 없음** | — |
| 3 | Stop hook 실패 메시지의 한글이 깨짐 | Claude가 어떤 테스트가 실패했는지 못 읽음 | hook 안의 테스트 실행에만 `JAVA_TOOL_OPTIONS=-Dfile.encoding=UTF-8` (커밋 `6eaf6d8`) | — |
| 4 | Claude가 mysql로 Flyway 기록표를 손으로 고칠 수 있음 | 서버는 뜨지만 내 DB와 다른 PC DB가 몰래 달라지고 Flyway도 못 잡음 | `Bash(*mysql*)`, `PowerShell(*mysql*)`를 **ask**(승인 창)로 (커밋 `2300df2`) | 코드로 접속 → 작업 6 규칙(부탁) / 끝까지는 DB 계정 권한(배포 때) |
| 5 | 막는 겹은 목록에 있는 **명령 모양**만 봄 (예: `python -c "open(…V10…,'w')…"`은 통과) | push된 V 파일이 바뀐 채 push → 두 PC 모두 체크섬 오류로 서버 안 뜸 | **결과 확인 겹**: 끝내기 전 Stop hook이 push된 상태와 비교해 V 파일 수정·삭제·이름 바뀜을 잡음 (커밋 `e8a64cb`, 아래 ⑤) | main에 안 합친 다른 브랜치로 push된 V 파일 → 사람 리뷰 + 작업 6 |

용어: **matcher** = settings.json에서 hook을 어떤 도구에 걸지 정하는 칸 / **ask** = 실행 전에 사람에게 승인 창을 띄우는 권한 규칙 / **기록표**(`flyway_schema_history`) = Flyway가 "어떤 V 파일을 어떤 지문으로 적용했나" 적어 두는, 각 PC DB 안의 테이블.

**① `git checkout` 정리 — 앞 칸 "어느 사진에서", 뒤 칸 "무엇을"**

커밋 = 그 순간 프로젝트 전체를 찍은 사진(`.git` 안에 쌓임). checkout = 그 사진을 꺼내 **작업 폴더에 덮어씀**. 쿼리를 실행하거나 커밋을 만들지는 않는다.

| 명령 | 하는 일 |
|---|---|
| `git checkout change` | change 브랜치로 이동 (폴더가 그 브랜치 사진이 됨, 섞이지 않음) |
| `git checkout -- V15.sql` | V15 하나를 **마지막 커밋** 내용으로 덮어씀 = 고친 것 버리기 (소스트리 "폐기") |
| `git checkout HEAD~3 -- V15.sql` | V15 하나를 **3커밋 전** 내용으로 덮어씀, 브랜치는 그대로 |
| `git checkout HEAD~3` (파일 없음) | 프로젝트 전체가 3커밋 전으로 → detached HEAD |

- `--` = "여기부터 파일 경로"라는 구분선. 앞 칸 생략 = 마지막 커밋, 뒤 칸 생략 = 전체.
- Git 2.23부터 둘로 나뉨: 브랜치 이동 = `git switch`, 파일 꺼내기 = `git restore` → **restore도 checkout ②와 같은 위험**.
- **커밋 안 한 수정은 어느 브랜치에도 속하지 않고 폴더에 떠 있다** → 브랜치를 옮기면 따라감(파일이 두 브랜치에서 같을 때. 다르면 Git이 이동 거부). 임시 폴더에서 확인: main에서 `a=999`로 고치고 change로 이동 → 폴더는 `a=999`, change 커밋 속은 `a=1`. 실무 실수: 엉뚱한 브랜치에 커밋 → 옮기기 전 `git status`, 필요하면 `git stash`.
- V 파일에 적용하면: `git checkout HEAD~3 -- V15` = **Edit로 V15를 옛 내용으로 고친 것과 결과가 같다.** 다른 건 글자 모양뿐 → 글자 검사 hook이 놓친 이유.

**② A안 vs B안 — 뜻을 글자로 쫓으면 끝이 없다**

| | A안: 전부 차단 ✅ 채택 | B안: 옛 커밋 지정만 차단 |
|---|---|---|
| 규칙 | migration 경로 + `git checkout`/`git restore` 글자 → 차단 | "옛 사진 지정" 모양(예: `--` 앞에 무언가)만 차단 |
| `git checkout HEAD~3 -- V15` | 차단 | 차단 |
| `git restore --source=HEAD~3 V15` / `-s HEAD~3` / `git checkout abc1234 V15` | 차단 | **뚫림** (모르는 모양) |
| `git checkout -- V15` (무해) | 차단 (오탐) | 통과 |

- B안이 뚫리는 이유: "옛 커밋 지정"이라는 **뜻**을 **글자 모양**으로 바꿔 찾아야 하는데 같은 뜻의 모양이 계속 나옴(`HEAD^^^`, `main@{3}`, 태그 이름…). 규칙을 늘릴수록 고장 위험(= 조용한 통과). `-x test`(작업 3), `fix.sql`(7-⑥)과 같은 구조.
- A안의 오탐은 사람이 메움: 메시지 "꼭 필요하면 멈추고, 사람에게 이유를 설명한 뒤 직접 실행해 달라고 요청". **오탐을 메우는 겹을 또 hook으로 두면** "이건 무해"를 글자로 판단해야 해서 B안 문제가 돌아옴 → 그 겹은 사람.
- 추가로 추천한 겹(→ **⑤에서 완료**): 끝내기 전에 "이미 push된 V 파일이 바뀌었나"를 **결과(파일 변화)로** 확인 (`git diff --diff-filter=MDR @{u} -- <migration 폴더>`). 명령 모양과 상관없이 잡힘.

**③ Stop hook 한글 깨짐 — 한 메시지 안에 인코딩 두 가지**

| 메시지 부분 | 누가 씀 | '발'의 바이트 | 인코딩 |
|---|---|---|---|
| "테스트가 실패했어요…" | hook 스크립트 | (UTF-8) | UTF-8 |
| `MockAuthGatewayTest > 발송한_번호로…` | Gradle 출력 | `b9 df` | **MS949** |

- 원인: Java **17**은 출력 인코딩 기본값을 OS(코드 페이지 949)에서 가져옴. Java 18부터 UTF-8 기본(JEP 400). `build.gradle`의 `options.encoding = 'UTF-8'`은 **소스를 읽을 때** 설정이라 무관.
- 해결 3안: ① hook 안에서만 `JAVA_TOOL_OPTIONS=-Dfile.encoding=UTF-8` ✅ 채택 (한 줄, 문제 난 곳만) / ② `gradle.properties`로 프로젝트 전체 (범위가 너무 넓음) / ③ 테스트 결과 XML에서 읽기 (XML은 원래 UTF-8, 스크립트가 길어져 고장 위험).
- 대가: 인코딩 설정이 다르면 Gradle 데몬이 하나 더 뜸(첫 실행 몇 초 느림).
- 처음엔 내 Bash 화면에서 안 깨져 보여 재현이 안 된 줄 알았음 → **바이트로 비교**해서 확인. 화면은 도구가 대신 해석해 줄 수 있으니 인코딩 문제는 바이트로 본다.

**④ mysql ask + DB 계정 권한**

- 이 PC는 mysql이 **PATH에 없음** → Claude는 `"/c/Program Files/MySQL/…/mysql.exe"` 전체 경로로 실행 → `Bash(mysql*)`(mysql로 **시작**)는 못 잡음 → 앞에도 `*`.
- 3가지 안: 안 넣음(작업 6 규칙만) / `Bash(mysql*)`(사실상 효과 없음) / **`Bash(*mysql*)` + `PowerShell(*mysql*)`** ✅ 채택.
- 승인 피로는 **얼마나 자주 뜨나**로 정해짐 — stylink는 JPA로 DB를 다뤄서 Claude가 mysql을 쓸 일이 드묾 → 드문 창은 경보로서 의미가 있음. 자주 뜨면 그때 낮춤(쓰면서 조정).
- **기록표 UPDATE는 A PC의 DB만 바꾼다** — 기록표는 git이 아니라 각 PC DB 안. B PC는 그대로 → 두 PC 모두 서버는 뜨는데 테이블이 다르고, 기록표가 "같다"고 해서 Flyway가 영영 못 잡음.
- **끝까지 막는 층 = 최소 권한(DB 계정 나누기)**, stylink는 방향만·배포(C 단원) 때 적용:

  | 계정 | 쓰는 쪽 | 권한 |
  |---|---|---|
  | `stylink_flyway` | Flyway (서버 켤 때 migration) | DDL + 기록표 읽기·쓰기 |
  | `stylink_app` | 서버가 돌며 데이터 저장 | **업무 테이블 데이터만 CRUD**, 기록표 권한 없음 |
  | root | 사람, 급할 때만 | 전부 |

  - Spring Boot: `spring.datasource.username`(앱) / `spring.flyway.user`(Flyway) 따로.
  - MySQL은 `stylink.*`로 준 권한에서 테이블 하나만 빼는 게 기본 설정에서 안 됨 → 테이블마다 GRANT.
  - 핵심은 **Claude가 어떤 열쇠를 갖고 있나** — Flyway 비밀번호는 IntelliJ 실행 설정에만 두고 셸 환경변수엔 앱 계정만 → 어떤 글자·코드로 접속해도 DB가 거절(`UPDATE command denied`).
  - 지금 stylink는 fo-api·bo-api·batch 모두 `root` + `${DB_PASSWORD}` 하나.

| 겹 | 맡는 것 |
|---|---|
| ask 규칙 | 흔한 길: Claude가 mysql을 직접 실행 → 사람이 확인 |
| 작업 6 규칙 | "validate 오류면 repair·검증 끄기·기록표 수정 금지 → 멈추고 보고" (시도 자체를 줄임, 부탁) |
| DB 계정 권한 | 끝까지 막기 (능력을 없앰) |

**일부러 실패시킨 결과**
- 가짜 입력 21개(임시 폴더) 모두 기대대로: 차단 13(PowerShell `Remove-Item`·`del`·`Set-Content`·`Move-Item`, checkout·restore 변형 6개, `git rm`, `rm`, `>`) / 통과 8(`cat`, `Get-Content`, `git log`, `git diff`, `Get-ChildItem`, migration 없는 `git checkout main`·`Remove-Item`, `./gradlew test`).
- 실제 도구: PowerShell `Remove-Item …V10… -WhatIf` → 차단 / `git restore --source=HEAD~1 …V10…` → 차단 / `Get-ChildItem` → 통과.
- Stop hook: `CODE_LENGTH` 6 → 5로 고장 낸 채 끝내려 하자 재시도 1/2로 멈춰 세움, 메시지 속 한글 테스트 이름 정상 → 원상복구.
- mysql: 전체 경로 `mysql.exe --version` → **자동 모드인데도 승인 창이 뜸**(ask가 자동 모드보다 우선) → 사용자가 거절.
- 시험 중 내 hook에 또 오탐 2번: `cp` + `ls …migration`을 한 줄에, `src/test` 경로 + `2>/dev/null`을 한 줄에 → 명령을 나누거나 Grep 도구로.

**헷갈렸던 점**: (나) checkout을 "쿼리를 실행해 버린다"로 봄(→ 파일 내용만 바뀜, 쿼리는 서버 켤 때) / checkout 뒤엔 브랜치 이름만 온다고 봄(→ `--` 뒤 파일 경로도) / 브랜치 이동이 "바뀐 내용을 들고 간다"는 내 표현(→ **내 표 표현 문제**: "바뀐 파일" = 두 브랜치 사이에 다른 파일) / 커밋 안 한 수정이 따라간다는 것 / B안 질문에 "3개 전으로 돌려 달라는 거니 막겠지"(→ hook은 뜻이 아니라 글자 규칙만, `fix.sql`과 같은 지점) / mysql이 이미 허용돼 있다고 봄(→ 허용 목록에 없음) / 기록표 UPDATE로 "A·B가 똑같이 업데이트"(→ 기록표는 각 PC DB 안) / 기록표가 무엇인지. **내 실수**: 커밋 안 한 새 V16을 `git restore`로 되돌리는 질문(→ 커밋된 적 없어 되돌아갈 내용이 없음, 질문 자체가 틀림) / 앱 계정에 기록표 "읽기만"(→ 읽기도 필요 없음). **잘한 점**: A안을 고르며 "무해한 것은 다른 겹으로 보완"을 스스로 제안 / 추천을 직접 물어 판단 근거를 확인 / ③ ask를 고르면서 "비집고 들어오는 건 DB에서 막는 방법"을 먼저 물음(능력을 없애는 층으로 스스로 연결).

**⑤ 결과 확인 겹 — push된 V 파일이 바뀌었나를 "결과"로 (12-15, 커밋 `e8a64cb`)**

> 배경: 막는 겹(PreToolUse Flyway hook)은 **명령 글자**를 본다. `python -c "open('…/V10…','w').write(…)"`처럼 목록에 없는 모양은 통과하고, 기존 Stop hook은 "테스트가 초록불인가"만 봐서 V 파일이 바뀐 사실 자체는 못 본다 → 두 겹 모두 통과 → push하면 V10을 이미 적용한 **모든 PC가 체크섬 오류로 서버가 안 뜸**(내 PC도 다시 켜는 순간). 반대로 DB를 새로 만든 PC는 바뀐 V10을 그대로 적용해 **조용히 다른 DB**가 됨.

| 어떤 사고를 막나 (쉽게) | 어떻게 | 못 막는 건 누가 |
|---|---|---|
| 어떤 도구·명령으로든 이미 push된 V 파일을 고치거나 지우고 끝내는 것 | Claude가 끝내려 할 때 Stop hook이 **push된 상태와 지금 폴더를 비교** → V 파일의 수정·삭제·이름 바뀜이 있으면 멈춰 세우고 "고치지 말고 보고" | main에 안 합친 다른 브랜치로 push된 V 파일 / push 전 V 파일을 내 DB에만 적용하고 고친 것 → 사람 리뷰 + 작업 6 규칙 |

용어: **`@{u}`**(upstream) = 지금 브랜치와 짝지어진 원격 브랜치(stylink main에선 `origin/main`). GitHub 실시간이 아니라 **내 `.git` 안의 책갈피**로, push·fetch·pull 때만 움직인다 → hook이 네트워크 없이 빠르게 비교 가능.

설계 질문 3개

| 질문 | 선택지 | 결론과 이유 |
|---|---|---|
| 1. 무엇과 비교? | `@{u}`(push된 상태) / `HEAD`(마지막 커밋) / 각 PC DB 기록표 | **`@{u}`**. `HEAD`는 Claude가 커밋까지 하면 diff가 비어 통과(작업 4와 같은 기준점 문제). DB 기록표는 7-⑥에서 기각(무거움) |
| 2. 걸리면 뭐라고? | A "되돌려라" + 재시도 2회 / B **"고치지 말고 바로 보고"** | **B**. 되돌리는 정상 길(`git restore`·Edit·`>`)은 막는 겹이 다 막음 → Claude는 남은 구멍(python)으로 고침 = **막는 겹을 피해 가는 길을 정상 해결법으로 학습**. 원래 하려던 변경도 사라짐. 사람은 hook에 안 걸려 `git restore` 한 줄이면 끝 |
| 3. `@{u}`가 없으면? (push 안 한 새 브랜치, worktree 세션) | A 통과 / B 무조건 멈춤 / C **`origin/main`으로 대체** | **C**. A는 뚫리고 B는 새 브랜치마다 오탐. 둘 다 없으면(원격 없는 저장소) 통과 |

- **확인하는 겹은 읽기만**: hook 안에서 main으로 이동(작업 폴더가 바뀜)이나 fetch·pull(느림, 오프라인 실패, pull은 합치기까지)은 하지 않는다. "작업 전 pull"은 사람 쪽 습관.
- **끝없는 반복 막기**: "보고하고 끝내"인데 파일은 그대로라 다시 끝내려 하면 또 막힘 → 임시 파일로 **요청마다 한 번만** 알림(작업 4의 횟수 세기, 환경 문제 가지와 같은 방식). 다음 요청에서 아직 안 고쳤으면 또 한 번 상기.
- 새 V 파일 추가(`A`)는 정상 작업이라 `--diff-filter=MDR`로 제외.
- 따로 스크립트(`check-pushed-migration.sh`)로 둠: 한 파일 = 한 일, Stop hook 여러 개는 동시에 실행, 재시도 횟수도 따로.

```mermaid
flowchart TD
    S[Claude가 끝내려 함] --> R{이번 요청에서 이미 보고?}
    R -- 예 --> OK[통과]
    R -- 아니오 --> B{"@{u} 있음?"}
    B -- 예 --> D["@{u}와 비교"]
    B -- 아니오 --> M{origin/main 있음?}
    M -- 예 --> D2[origin/main과 비교]
    M -- 아니오 --> OK
    D --> C{V 파일 수정·삭제·이름 바뀜?}
    D2 --> C
    C -- 없음 --> OK
    C -- 있음 --> STOP["멈춰 세움: 고치지 말고 보고<br/>+ 사람용 git restore 명령"]
```

**미리보기 (임시 가짜 저장소, 10가지 모두 기대대로)**: 바뀐 것 없음·새 V16 추가·보고 후 재종료·똑같은 내용 다시 쓰기·원격 없는 저장소 → 통과 / python 수정(커밋 전)·커밋까지 함·push 안 한 새 브랜치에서 수정·삭제·이름 바뀜 → 멈춤.
- 처음엔 "똑같은 내용 다시 쓰기"가 멈춤으로 나옴 → hook이 아니라 **시험 쪽 문제**: Windows python은 텍스트 모드로 쓰면 줄 끝이 `\r\n` → 바이트가 다름. stylink PC는 `core.autocrlf=true`라 git이 비교 때 줄바꿈을 맞춰 "변경 없음" → 가짜 저장소도 같은 설정으로 하니 통과(작업 2-남음의 autocrlf가 실제로 나온 사례).

**일부러 실패시킨 결과 (실제 stylink)**
- python으로 V1 끝에 `-- hook test` 한 줄 추가 → Flyway hook 통과(예상대로 구멍) → 턴 끝에서 새 hook이 **멈춰 세움**, Claude는 되돌리지 않고 보고만 → 다음 요청에서도 한 번 더 상기 → **사용자가 터미널에서 `git restore` 한 줄**로 원상복구 확인.
- 발견: 메시지 맨 앞에 git 줄바꿈 경고(`LF will be replaced by CRLF`)가 섞임(경고도 stderr라서). 고치는 법 두 가지를 비교:

  | | `2>/dev/null` | `git -c core.safecrlf=false diff` ✅ |
  |---|---|---|
  | 버리는 것 | git의 모든 오류·경고 | 줄바꿈 경고만 |
  | 기준점이 깨지는 등 진짜 오류일 때 | 오류가 버려져 결과가 빈 칸 → "변경 없음"으로 **조용히 통과(fail-open)** | 오류가 그대로 보임 |

  → **필요한 것만 정확히 끈다.** 오류를 숨기면 "검사 못 함"과 "문제없음"이 똑같아 보인다.

**헷갈렸던 점**: `@{u}`가 정확히 무엇인지(→ upstream, 내 `.git` 안의 책갈피) / "되돌려라"면 Flyway hook에 막혀 2번 시도 후 끝난다고 봄(→ 막히면 다른 길(python)을 찾아 **구멍으로 고침**) / python으로 옛 내용을 쓰면 또 체크섬 오류라고 봄(→ `git show`로 정확히 읽으면 성공, 진짜 문제는 "구멍으로 성공"하는 것) / `@{u}`가 없을 때 hook 안에서 main으로 가 fetch·pull하자고 함(→ 확인 겹은 읽기만). **내 실수**: "책갈피가 오래됐다"를 C안 구멍 힌트로 줌(→ 내 폴더에 있는 파일은 받을 때 책갈피도 같이 움직여서 구멍이 아님, 진짜 구멍은 "main하고만 비교"). **잘한 점**: 두 hook 통과 + 최종 피해(두 PC 모두 서버 안 뜸)를 끝까지 말함 / `HEAD` 기준의 구멍(커밋하면 통과)을 바로 짚음 / "A안은 우리 규칙을 어긴다"로 막는 겹과 맞물리는 판단 / 무한 반복 → 횟수 제한을 바로 연결 / "남의 브랜치를 main 전에 받을 일이 있나" 실무 감각으로 의심.

#### 7-⑧ 작업 6 — CLAUDE.md 규칙 (부탁 층) ✅ (12-19, 커밋 `98c5bc6`, `6b96ada`)

> 배경: hook은 **글자 모양**만 볼 수 있어 "의도·판단"이 들어간 사고(기대값을 몰래 바꾸기, 오류를 가짜로 끄기)는 못 막는다. 그 빈자리를 CLAUDE.md 규칙(부탁)이 **어길 확률을 낮추는** 쪽으로 맡는다. 부탁이라 "막았다"가 아니라 "줄였다".

**한눈에 보기 (처음 보는 사람용)**

| 규칙 | 어떤 사고를 막나 (쉽게) | 어디에 두었나 (이유) | 그래도 못 막는 건 누가 |
|---|---|---|---|
| ① 테스트는 명세 — 틀려 보이면 고치지 말고 멈추고 묻기 | 테스트 기대값을 바꿔 "가짜 통과" → 틀린 동작을 지키는 테스트가 커밋됨 (개수 그대로라 hook·Stop hook 모두 통과) | **루트 CLAUDE.md 맨 위** (테스트 폴더는 모듈마다 생겨 하위 파일이면 복사본 5개) | 사람 리뷰(테스트 diff) / B3 CI AI 리뷰(조언) |
| ② Flyway validate 오류는 알람 — repair·검증 끄기·기록표 수정 금지, 멈추고 보고 | 오류만 끄고 PC마다 DB가 몰래 달라짐 | **루트 맨 위** (오류는 migration 파일을 안 열어도 테스트·빌드 중에 나타남 → 하위 파일이면 안 읽힐 수 있음) | mysql은 ask / 끝까지는 DB 계정 권한(배포 때) |
| ③ 로컬 DB에 적용한 V 파일을 고쳤으면 커밋 전 DB 재생성 요청 | 커밋 전이라도 체크섬이 달라져 서버가 안 뜸 | **`migration/CLAUDE.md`** (V 파일을 고치려면 Edit 전에 반드시 Read → 그때 읽힘) | Read 없이 고치는 길(python 등) → 커밋됐으면 hook 2개, 아니면 사람 |

용어: **하위 폴더 CLAUDE.md** = 그 폴더의 파일을 Claude가 읽을 때 함께 읽히는 규칙 파일(루트는 세션마다 통째로 읽힘) / **`flyway repair`** = 기록표만 고치는 명령(아래 ②).

**① 어디에 둘까 — "그 규칙이 필요한 순간에 Claude가 무엇을 읽고 있나"**
- 맨 아래(진행 상태 뒤)에 붙이면: 250줄 중 3줄이라 비중이 묽어지고(Context Rot), 이력 사이에 있어 **규칙이 아니라 이력처럼** 읽힘 → 기대값 수정 → 가짜 통과.
- **같은 규칙을 두 곳에 쓰지 않는다**: 한쪽만 고치면 서로 달라짐(B1 층 충돌). 규칙마다 한 곳.
- 루트는 이미 "무조건 읽힘" — 문제는 읽히느냐가 아니라 **비중**. 그래서 맨 위 짧은 블록. `@파일` import로 별도 파일로 빼도 Claude 입장에선 맨 위에 쓴 것과 같음.
- CLAUDE.md는 어디에 써도 **부탁**. "무조건 지키게"는 hook(강제)의 몫.

**② `flyway repair`가 오류를 사라지게 하는 방법 (= 알람 끄기)**

| 시점 | 기록표 V10 지문 | 폴더 V10 지문 | 실제 칸 | 서버 |
|---|---|---|---|---|
| V10 수정 후 | 111 | 222 | VARCHAR(20) | ❌ 체크섬 오류 |
| repair 후 | **222로 덮어씀** | 222 | **VARCHAR(20) 그대로** | ✅ |
| 새 PC | 222 | 222 | VARCHAR(30) | ✅ |

- repair = 기록표의 지문을 지금 파일 지문으로 덮어씀 + 실패 기록 삭제 + 사라진 파일 표시. **테이블은 안 바꿈.** → 두 PC 모두 서버가 뜨고 Flyway도 "문제없음"인데 칸이 다름(다르다고 알려 줄 수단을 지움).
- 정상 해결: V10 되돌리고 바꿀 내용은 새 V 파일 / 꼬였으면 로컬 DB 재생성. repair가 정당한 경우(MySQL에서 실패 기록만 남음)는 사람이 판단.

**③ 문장 모양 — 이유 + 대안 행동 + 좁은 범위**

| 요소 | 왜 | ✗ 나쁜 예 "테스트 수정 금지" |
|---|---|---|
| 이유 | 규칙에 없는 상황도 이유에 비추어 판단 | 왜인지 없음 |
| 대안 행동 | 막히면 다른 길을 찾는 버릇 → 정해진 출구(멈추고 묻기) | 막히면 뭘 할지 없음 |
| 좁은 범위 | 정당한 수정(새 테스트 추가, 사용자가 정책 변경 요청)은 막지 않음 | 너무 넓어 정당한 작업도 멈추거나 "이건 예외겠지" |

**④ 규칙과 이력 나누기 (`6b96ada`)**
- CLAUDE.md 260줄 중 약 65줄이 **이력**(Phase 체크리스트, 현재 진행 상태) — 계속 늘어나며 규칙을 묻는 쪽. → `docs/progress.md`로 글자 그대로 옮기고 CLAUDE.md엔 "세션 시작·'다음 할 일' 질문 때 progress.md 먼저 읽기" 한 절(205줄).
- 자동으로 안 읽히는 대가 → 그 한 절이 부탁으로 메움. 놓쳐도 사고는 아니라(사람이 바로 알아챔) SessionStart hook(강제)까진 안 씀 — 강제는 사고로 이어지는 것에만. 자주 무시되면 그때 올림.
- 진행 내용 두 곳 → **역할로 나눔**: `progress.md`(공개) = 무엇을 끝냈나(사실) / 메모리 `project-progress.md`(비공개) = 다음에 무엇을 조심하며 이어 하나(판단).

**⑤ 큰 프로젝트에서 규칙이 늘면 — 한 파일에 쌓지 않는다**

| 대안 | 무엇을 옮기나 |
|---|---|
| 기계로 옮기기 (가장 중요) | 검사 가능한 규칙 → 포매터·린터·정적 분석·hook·CI. 글은 부탁, 기계는 강제 |
| 하위 폴더 CLAUDE.md | 모듈별로 **다른 것만** (공통은 위, 같은 내용은 한 곳, 미리 만들지 않음) |
| 가리키기 | 긴 정책 → "`BusinessPolicy.java`를 봐" |
| Skills | 가끔 하는 절차 → 필요할 때만 읽힘 (B6) |
| 코드처럼 관리 | 모든 CLAUDE.md를 PR 리뷰·낡은 규칙 삭제·반복 실수 시 추가·이유 기록 |

몇 줄부터 묽어지는지 정해진 숫자는 없음 — 기준은 **"이 줄을 지우면 Claude가 실수하나?"**

**남는 구멍**: 규칙 무시하고 기대값 수정(사람 리뷰·B3) / ③은 Read 없이 고치면 안 읽힘 / ②를 무시한 repair(ask·DB 권한) / Claude가 CLAUDE.md 자체를 고쳐 규칙 삭제(사람 리뷰·B3 PR) / progress.md를 안 읽음(메모리가 받침). 부탁은 hook처럼 "막혔다"를 볼 수 없어 **시험은 관찰 수준** — 한 번 지켰다고 항상 지키는 건 아님(비결정적).

**B2 결론 — 세 층이 서로의 구멍을 메운다 (심층 방어)**

| 층 | 역할 |
|---|---|
| hook·권한 (작업 1~5) | **모양**으로 알 수 있는 것을 **강제**로 막음 |
| CLAUDE.md (작업 6) | **의도·판단**이 필요한 것을 **부탁**으로 줄임 |
| 사람 리뷰 + CI (B3) | 둘 다 놓친 것을 **결과**로 잡음 |

**헷갈렸던 점**: 규칙을 하위와 루트 **둘 다** 넣어야 하나(→ 규칙마다 한 곳, 중복은 어긋남) / `flyway repair`가 무엇을 고치는지(→ 기록표만, 테이블은 그대로) / 루트에 "무조건 보게"(→ 이미 통째로 읽힘, 문제는 비중 / 지키게 하는 건 hook) / "고려할 점"이 위험인지 복잡함인지(→ 둘 다 작은 대가) / 세션마다 사용자가 "progress.md 읽어"라고 말해야 하나(→ CLAUDE.md 문장이 대신, 부탁 = Claude가 스스로 판단한다는 뜻) / "코드처럼 관리"의 대상(→ 모든 CLAUDE.md). **잘한 점**: 맨 아래 규칙의 최종 피해(가짜 통과)까지 말함 / 규칙엔 이유와 대안이 있어야 한다를 스스로 / **이력과 규칙은 다르니 나눠야 한다**를 스스로 짚음(작업 6의 가장 큰 개선) / 큰 프로젝트 대안을 5가지로 스스로 정리 / "진행 내용 두 곳은 어떻게?"·"공개에 있으면 안 되는 것은?"까지 확장 → 강의 요약을 비공개로 옮김(`3b0f165`).

---

## 강의 그림 해설

course-analysis.md B2: 강의 ⑦의 **실행 파이프라인**(Plan 승인 → PreToolUse·deny·sandbox → 실행 → Stop Hook 통과/실패 시 재시도) → 개념 2. 공식 문서 기준 PreToolUse가 권한 검사보다 먼저. **Sandbox 켜기 전후 비교**는 네이티브 Windows 미지원이라 실습 생략 — 개념 5의 "갇힘/안 갇힘" 표와 건물 보안 비유로 대신.

---

## stylink에 적용하면 (처음 계획 — 진행 상황은 개념 7 표)

| 대상 | 방법 | 위치 |
|---|---|---|
| Flyway 기존 V 파일 수정 | PreToolUse hook (기존 파일만 차단, 새 파일 허용) + Flyway validate | `.claude/settings.json` |
| 테스트 삭제·`@Disabled` | PreToolUse hook (fail-closed) | 〃 |
| `git push --force` | deny (예제) | 〃 |
| 끝내기 전 테스트 | Stop hook — 코드 변경 시에만, 재시도 제한, 환경 문제는 바로 보고 | 〃 |
| 테스트 변경 안내 | Stop hook (편의용) | 〃 |
| 금액 `equals` | Error Prone/ArchUnit — Step 3~4 또는 B3 | build.gradle / 테스트 |

---

## 참고 자료 (열어서 확인함, 2026-12-10)

- [Claude Code 훅 — 공식 한국어](https://code.claude.com/docs/ko/hooks) · "훅 수명 주기" 그림 + "Exit code" 부분 · 10분
- [권한 구성 — 공식 한국어](https://code.claude.com/docs/ko/permissions) · "권한 규칙 구문", "규칙, 훅, mod 간의 우선순위", "설정 우선순위" · 10분
- [샌드박싱 — 공식 한국어](https://code.claude.com/docs/ko/sandboxing) · "샌드박스가 제한하는 항목" + "샌드박스 외부에서 실행되는 항목" · 확인할 것: 뭐가 갇히고 뭐가 안 갇히나 · 7분
- [Checkpointing — 공식 한국어](https://code.claude.com/docs/ko/checkpointing) · "체크포인트 작동 방식"의 "되감기 및 요약" + "제한 사항" 전체 · 확인할 것: 무엇이 되돌려지고 무엇이 안 되나 · 7분
