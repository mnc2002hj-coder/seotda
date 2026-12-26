# 서버 정산·셔플 배포 전 체크리스트

> 상태: **코드 준비 완료, 함수 배포 안 함.** 아래 1번(요금제) 확인 전에는 함수를 배포하지 않는다.
> 통합 규칙(`database.rules.server.json`)은 함수 배포 전에도 게시할 수 있다. 오히려
> 2026-12-25 실제 게임 페이로드(방 생성 rooms·roomIndex, cloudSaves
> {data,version,updatedAt}, leaderboard, reports, joinRequests, actions)를
> 캡처해 테스트 계정으로 게임 데이터베이스에 직접 PUT하고 필드를 하나씩
> 제거·수정해 대조한 결과, 라이브 규칙이 여전히 최소 스키마 버전임을
> 확인했다. 통과는 cloudSaves {updatedAt}만, rooms
> {hostUid,status,createdAt,updatedAt,isPrivate}, roomIndex
> {hostUid,status,updatedAt,isPrivate}뿐이고, 방장이 자기 방에
> settings/mode=2 하나만 써도 거부된다. 값 검증 문제가 아니라 필드 자체가
> 라이브 규칙에 없는 것이므로 페이로드를 바꿔서는 열리지 않는다.
> 게시는 게임이 보는 `seotda-28034-default-rtdb`(asia-southeast1)에 적용되지
> 않은 상태이므로, 그 데이터베이스 규칙 탭에 통합본을 게시하는 일이 지금 필요하다.
> 실제 페이로드 전 항목은 통합 규칙의 허용 필드·길이 조건과 대조해 맞는 것을
> 확인했고, 내장 JSON과 이 파일도 서로 동일하다. 게시 후 서버 저장·복원,
> 방 생성, 초대 입장, 비밀번호, 관전, 재접속, 승계, 돈 보내기, 랭킹, 신고를
> 실제 Firebase로 다시 테스트해야 한다. 이번 테스트 계정과 테스트 방·기록은
> 삭제했다(연결 오류로 중단된 첫 실행의 빈 테스트 계정 3개는 인증에만 남아 있다).

## 1. 먼저 확인할 것 — 요금제 (Blaze 필요 여부)

- Cloud Functions(2세대) 배포에는 **Firebase Blaze(종량제) 요금제가 필요**하다.
  Spark(무료) 요금제에서는 함수 배포 자체가 막힌다. 결제 수단 등록이 선행 조건이다.
- 확인할 곳: Firebase 콘솔 → 프로젝트 `seotda-28034` → 좌하단 요금제 표시(Spark/Blaze),
  사용량 및 결제 → 세부정보.
- Blaze로 올리기 전에 반드시:
  - [ ] Google Cloud 콘솔에서 **예산 알림**(예: 월 1,000원·5,000원) 설정
  - [ ] 함수 `maxInstances: 10` 상한 유지 확인(폭주 비용 차단, `functions/index.js`)
  - [ ] RTDB·Authentication도 Blaze에서 종량 과금 대상임을 인지(무료 한도 내에서는 0원)

## 2. 예상 비용 구조 (호출 수 기준)

판당 함수 호출은 약 6~15회다: startHand 1 + recordBet(베팅 중 투입금이 바뀔 때)
+ submitClaim(실제 플레이어 수만큼) + settleHand 1 + revealSeed 1.
지갑 조회(getWallet)는 로비 진입 때만 부르는 것을 권장한다.

| 항목 | 무료 한도(월, Blaze에도 적용) | 초과 시 |
| --- | --- | --- |
| 함수 호출 | 200만 회 | 호출당 소액 과금 |
| 컴퓨팅 시간 | 400,000 GB-초 / 200,000 GHz-초 | 사용량 비례 |
| 아웃바운드 | 5GB | 사용량 비례 |
| RTDB 저장·다운로드 | 1GB 저장 / 10GB 다운로드 | 사용량 비례 |

- 예: 하루 1,000판이면 월 약 18만~45만 호출로 무료 한도의 9~23% 수준이다.
  하루 5,000판이면 월 90만~225만 호출로 무료 한도를 넘을 수 있다.
- 위 수치는 일반적인 Firebase 무료 한도 기준이며, **배포 직전 콘솔 가격 페이지에서 재확인**한다.
- 비용 폭주 요인: 재시도 루프, getWallet 남발, maxInstances 상한 해제. 셋 다 코드에서 막아 뒀다.

## 3. 설계 요약 (무엇이 서버로 옮겨가나)

| 항목 | 지금(폴백) | 배포+전환 후 |
| --- | --- | --- |
| 셔플·배분 | 방장 브라우저 | 서버 씨앗 셔플, 시작 전 씨앗 해시 공개, 종료 후 씨앗 공개 검증 |
| 내 패 | private/{uid} 본인만 읽기, 방장이 씀 | private/{uid} 본인만 읽기, **서버만 씀**(serverMode 방) |
| 승자 판정 | 방장 브라우저 | 서버가 비밀 패로 재계산(선택이 실제 패와 다르면 거부) |
| 정산 | 각자 자본금 동기화 | handId당 한 번만, 서버 지갑(wallets/{uid})에 델타 반영 |
| 친구 방 | 랭킹·시즌·잭팟 지급 제외 | 동일. 방 종류는 서버가 방 설정에서 읽어 정산 때 바꿀 수 없음 |
| 개인 잭팟 | 계정 풀, 초광땡·판돈 1만 이상만 지급 | 동일 규칙을 서버 지갑에서 적용 |

남는 한계(정직하게): 베팅 과정 자체는 아직 클라이언트가 진행한다. 정산 주장은
각자 본인이 submitClaim으로 제출한 것만 쓰고 판돈은 투입금 합+이월분으로 서버가
계산하므로 방장이 남의 다이·투입금을 지어낼 수 없지만, 베팅 중 투입금 잠금(recordBet)이 없는 참가자는 정산이 막히고, AI 투입금은
서버 장부 잔액을 넘을 수 없지만, 베팅 액션 자체를 서버가 진행하지는 않는다. 내 패는 방장에게도 전달되지 않고
본인 private 경로로만 읽는다. 완전한 서버 베팅은 다음 단계다. 서버 지갑 잔액의
화면 표시 동기화도 전환 후 검증 항목이다(정산 기준은 이미 서버 지갑이다).

## 4. 배포 순서 (요금제 확인 후에만)

1. [ ] Blaze 전환 + 예산 알림 (1번 항목)
2. [ ] 로컬 테스트: `node --test functions/test/core.test.js` 전부 통과 확인
3. [ ] 에뮬레이터 확인(선택): `cd functions && npm install && npm run serve`
4. [ ] 함수 배포: `firebase deploy --only functions --project seotda-28034`
   - 이 단계에서는 클라이언트 스위치가 꺼져 있어 게임 동작이 바뀌지 않는다.
5. [ ] 테스트 계정으로 함수 직접 호출 확인(startHand → settleHand → revealSeed,
       같은 handId 재요청 시 `duplicate: true`이고 지갑이 두 번 움직이지 않는지)
6. [ ] 규칙 게시: `database.rules.server.json`(통합본)을 콘솔 RTDB 규칙에 게시
   - 게시 위치: Realtime Database → 데이터베이스 **seotda-28034-default-rtdb**
     (asia-southeast1) → 규칙 탭. Firestore나 다른 데이터베이스에 게시하면 적용 안 됨.
     게시 후 새로고침해 `cloudSaves`·`serverMode`가 보이는지 확인한다.
   - 통합본 요지: 서버 전용 경로(serverHands·serverSecrets·roomServerState·
     wallets·settlements) 추가. `rooms/{code}/private` 쓰기는 일반 방에서는 방장만,
     서버 정산 방(`serverMode=true`, 방 생성 때만 정해지고 변경 불가)에서는 서버만.
   - 그래서 규칙을 먼저 게시해도 스위치가 꺼진 클라이언트의 온라인 게임이 깨지지
     않는다. 2026-12-25 통합본 게시 안내 뒤 테스트 계정 3개로 필드 단위까지
     다시 대조한 결과, 라이브 규칙은 통합본이 아니라 최소 스키마 버전이다:
     cloudSaves는 updatedAt만 쓰고 data·version은 거부, roomIndex는
     hostUid·status·updatedAt만, rooms는 hostUid·status·createdAt·updatedAt만
     통과하고 settings·isPrivate·joinNonce·players·game·private·actions·
     joinRequests·migration 쓰기와 leaderboard 조회·등록, reports 접수,
     wallets 본인 읽기는 거부된다. 즉 게시는 게임 데이터베이스
     (seotda-28034-default-rtdb, asia-southeast1)에 적용되지 않았다.
     콘솔에 cloudSaves·rooms·roomIndex가 보여도 통합본 게시가 아니므로,
     규칙 탭 상단 주소가
     `seotda-28034-default-rtdb.asia-southeast1.firebasedatabase.app`인지
     확인하고 게시한 뒤 새로고침해 serverMode·joinRequests가 보이는지
     확인하고 1·2번 테스트를 다시 돌린다.
7. [ ] 클라이언트 스위치 전환: `index.html`의 `SERVER_SETTLEMENT_DEFAULT`를 `true`로
       바꾸거나, 테스트 기기에서 `localStorage.setItem('seotdaServerSettlement','on')`
8. [ ] GitHub 업로드 후 두 기기 체크리스트 + 친구 방 보상 분리 + 잭팟 지급 재확인

## 5. 롤백 방법

- 스위치만 끄면(`SERVER_SETTLEMENT_DEFAULT=false` 재배포, 또는 localStorage 제거)
  즉시 기존 방식으로 돌아간다. 통합 규칙은 일반 방에서 방장 private 쓰기를
  허용하므로 규칙은 되돌리지 않아도 된다. 이미 만들어진 서버 모드 방은
  private가 서버 전용이라 새로 방을 만들어야 한다.
- 함수 자체는 내려도 게임에 영향이 없다(스위치 꺼짐 = 호출 없음).
  `firebase functions:delete startHand settleHand revealSeed getWallet --region asia-southeast1`
- 서버 지갑(wallets)·정산 원본(settlements)은 롤백해도 지우지 않는다.
  다시 전환하면 appliedHands 마커 덕에 중복 지급 없이 이어진다.

## 6. 파일 목록

- `functions/index.js` — startHand·recordBet·submitClaim·settleHand·revealSeed·getWallet
- `functions/lib/core.js` — 셔플·족보·정산·잭팟·멱등 적용 순수 로직
- `functions/test/core.test.js` — 중복 방지·해시 검증·친구 방 제외 단위 테스트
- `functions/package.json` — Node 20, firebase-functions v5 / firebase-admin v12
- `firebase.json` — 함수·규칙·에뮬레이터 설정
- `database.rules.server.json` — 통합 규칙(지금 게시 가능, 게시해야 동기화·방 생성이 열림)
- `docs/server-settlement-checklist.md` — 이 문서

`functions/`·`docs/`·`firebase.json`·규칙 파일은 GitHub 저장소에 함께 올려도
GitHub Pages 게임 주소에는 영향이 없다(정적 파일로만 존재, node_modules 미포함).

## 2026-12-26 검토 반영 (P0/P1) — 코드 준비 완료, 배포·게시·푸시 안 함

### P0 서버 정산
- 클라이언트 stake 신뢰 제거: 투입금은 `recordBet` 증분 원장(`amountDelta`+`clientSeq` 멱등)으로만 쌓이고,
  `submitClaim`은 패 선택(chosenIds/chosenKey)만 받는다. folded·openOrder는 서버가 원장과 좌석 순서로 계산한다.
- `ensureWallet`: cloudSaves 자본금 이전 제거, 고정 초기값(100,000냥)으로만 개설한다.
- `applyToWallet`: 잔액 부족분을 클램프해 지우지 않고 빚(debt)으로 기록해 다음 수입에서 상계한다(돈복사 방지).
- `startHand`: playerUids 중복·정원·settings mode/seats/roomKind 검증, AI는 고정 좌석 ai-seat-1..4만 허용(무한 재발급 차단).
- 방 세션 분리: roomCode+createdAt 해시로 carryPot·AI 장부·매칭 등록을 분리한다(방 번호 재사용 안전).
- 잭팟은 승자가 실제로 받는 pot(jackpotPot, 다시하기 이월 제외) 기준. settlements applying 임대 만료 시 복구 경로 있음.
- quick 구멍 차단: 빠른 대전 매칭 등록(registerQuickJoin)이 없는 quick 방 참가자는 친구 방으로 처리해 경쟁 보상을 제외한다.
- 서버 지갑 단일 소스: 클라이언트는 me.chips로 자본금을 덮지 않고 서버 잔액 변화량만 반영한다.
- 남는 한계: 베팅 턴 전체를 서버 상태머신으로 진행하는 완전한 서버 베팅은 후속 단계다.
  지금은 증분 원장·상한(cap)·다이 고정·선택 제출 뒤 투입 고정으로 claim stake 신뢰를 제거한 단계다.

### P0 출시 차단
- 운영 UI(규칙·두 기기 테스트·서버 정산)는 `?ops=1` 또는 운영자 기기 설정에서만 보인다.
- 상점 준비중 섹션 제거. 개인정보처리방침(privacy.html)·이용약관(terms.html)·계정 삭제 안내(account-deletion.html) 추가.
- 계정 삭제 Cloud Function(deleteAccount): 최근 재인증 본인만, cloudSaves·wallets·leaderboard·reports·인증 삭제.
- [ ] 수동: 법적 페이지에 운영자 이름·실제 연락처 입력, 스토어에 개인정보·계정 삭제 URL 등록.

### P1 규칙
- roomIndex 최소화: 방장 이름·인원·상태·설정만 공개(참가자 uid·joinNonce·판돈 비공개).
- leaderboard 클라이언트 쓰기 금지, 서버 정산만 기록. game validate·players 정원·joinRequests 덮어쓰기 방지.
- reports는 본인 또는 `admins/{uid}=true` 운영자만 읽기. [ ] 수동: 운영자 uid를 admins에 등록.

### P1 시간/보상 · 첫 30초
- 보상 날짜는 서버 시간(.info/serverTimeOffset)+한국 날짜 기준. me.chips 덮어쓰기 제거(변화량만 반영).
- 게스트 플레이(가입 없이 AI전, 기기 기록만), 첫 실행 튜토리얼 안내, 베팅 버튼 툴팁,
  엠블럼 정적 표시, 핀치줌 허용, 폰트 12px 이상, 카드 확대, safe-area, 터치 44px, manifest+스플래시.

### 남은 수동 조치
1. [ ] Blaze 전환 여부 결정 + 예산 알림 (친구 몇 명 규모면 무료 범위 유지 가능, 단 함수 배포에는 Blaze 필요)
2. [ ] Cloud Functions 배포 (`firebase deploy --only functions`)
3. [ ] database.rules.server.json을 seotda-28034-default-rtdb(asia-southeast1)에 게시
4. [ ] 서버 정산 스위치 전환 후 두 기기 테스트(저장·초대·비밀번호·관전·재접속·승계·친구 방 분리·잭팟·계정 삭제)
5. [ ] 운영자 이름·연락처를 법적 페이지에 입력, admins/{uid} 등록, 스토어 URL 등록
6. [ ] GitHub 업로드는 수정 내역 확인 뒤 별도 진행
