# 서버 정산·셔플 배포 전 체크리스트

> 상태: **코드 준비 완료, 배포 안 함.** 아래 1번(요금제) 확인 전에는 배포하지 않는다.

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
| 내 패 | private/{uid} 본인만 읽기, 방장이 씀 | private/{uid} 본인만 읽기, **서버만 씀** |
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
6. [ ] 규칙 게시: `database.rules.server.json`을 콘솔 RTDB 규칙에 게시
   - 기존 규칙과의 차이: 서버 전용 경로(serverHands·serverSecrets·roomServerState·
     wallets·settlements) 추가, `rooms/{code}/private` 쓰기를 서버 전용으로 변경.
   - ⚠️ 이 규칙을 게시하면 스위치가 꺼진 클라이언트는 private 패를 못 써서 온라인
     게임이 깨진다. **규칙 게시와 스위치 전환은 같은 배포에서 함께** 한다.
7. [ ] 클라이언트 스위치 전환: `index.html`의 `SERVER_SETTLEMENT_DEFAULT`를 `true`로
       바꾸거나, 테스트 기기에서 `localStorage.setItem('seotdaServerSettlement','on')`
8. [ ] GitHub 업로드 후 두 기기 체크리스트 + 친구 방 보상 분리 + 잭팟 지급 재확인

## 5. 롤백 방법

- 스위치만 끄면(`SERVER_SETTLEMENT_DEFAULT=false` 재배포, 또는 localStorage 제거)
  즉시 기존 방식으로 돌아간다. 단, 서버 규칙이 게시된 상태에서는 private 쓰기가
  막혀 있으므로 **규칙도 함께 이전 버전으로 되돌려야** 한다.
  - 이전 규칙 텍스트는 게임 환경설정 → Firebase 규칙·호환성에서 복사할 수 있다.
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
- `database.rules.server.json` — 배포 후 게시할 규칙 초안(지금 게시 금지)
- `docs/server-settlement-checklist.md` — 이 문서

`functions/`·`docs/`·`firebase.json`·규칙 파일은 GitHub 저장소에 함께 올려도
GitHub Pages 게임 주소에는 영향이 없다(정적 파일로만 존재, node_modules 미포함).
