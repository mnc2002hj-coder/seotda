'use strict';
/*
 * 요괴섯다 Cloud Functions (2세대, asia-southeast1 — RTDB와 같은 리전)
 *
 * ⚠️ 배포 전 확인: Cloud Functions 배포에는 Firebase Blaze(종량제) 요금제가 필요합니다.
 *    Spark(무료) 요금제에서는 배포 자체가 막힙니다. 요금제 확인·예산 알림 설정 전에는
 *    배포하지 마세요. 자세한 순서는 docs/server-settlement-checklist.md 참고.
 *
 * 함수
 * - startHand   : 서버 셔플. 씨앗 해시 공개, 패는 private/{uid}에 본인만 읽게 배분.
 * - settleHand  : handId당 한 번만 정산(멱등). 서버가 비밀 패로 승자·델타·잭팟을
 *                 다시 계산해 wallets/{uid}에 반영한다.
 * - revealSeed  : 정산 끝난 판의 씨앗 공개(셔플 검증용).
 * - getWallet   : 내 서버 지갑 조회(없으면 1회 이전 후 생성).
 *
 * RTDB 경로
 * - serverHands/{handId}    공개 메타(씨앗 해시·방·종류·상태). 클라이언트 쓰기 금지.
 * - serverSecrets/{handId}  씨앗·덱·전원 패. 클라이언트 읽기/쓰기 전면 금지.
 * - settlements/{handId}    정산 원본. 참가자만 읽기, 클라이언트 쓰기 금지.
 * - wallets/{uid}           자본금·개인 잭팟. 본인만 읽기, 클라이언트 쓰기 금지.
 * - roomServerState/{code}  이월 판돈 등 서버 상태. 클라이언트 접근 금지.
 * 규칙 초안은 database.rules.server.json 참고(배포 후에만 게시).
 */
const { onCall, HttpsError } = require('firebase-functions/v2/https');
const { setGlobalOptions } = require('firebase-functions/v2');
const admin = require('firebase-admin');
const core = require('./lib/core');

setGlobalOptions({ region: 'asia-southeast1', maxInstances: 10 });
admin.initializeApp();
const db = admin.database();

const CALL_OPTS = { cors: true, timeoutSeconds: 30, memory: '256MiB' };

function requireAuth(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError('unauthenticated', '로그인이 필요합니다.');
  }
  return request.auth.uid;
}
function cleanCode(v) {
  const s = String(v || '');
  if (!/^\d{6}$/.test(s)) throw new HttpsError('invalid-argument', '방 번호가 올바르지 않습니다.');
  return s;
}
function cleanHandId(v) {
  const s = String(v || '');
  if (!/^[A-Za-z0-9_-]{8,64}$/.test(s)) throw new HttpsError('invalid-argument', 'handId가 올바르지 않습니다.');
  return s;
}

/* 지갑이 없으면 cloudSaves 기록에서 딱 한 번만 이전한다.
 * 이전 이후에는 서버 지갑만 기준이라 클라이언트 자본금 위변조가 정산에 닿지 않는다.
 * 이전 값은 상한을 둬 부풀린 저장본이 그대로 넘어가지 않게 한다. */
async function ensureWallet(uid) {
  const ref = db.ref('wallets/' + uid);
  const snap = await ref.once('value');
  if (snap.exists()) return snap.val();
  let balance = 100000;
  let jackpotPool = core.JACKPOT_BASE;
  try {
    const saveSnap = await db.ref('cloudSaves/' + uid).once('value');
    const raw = saveSnap.exists() && saveSnap.val() && saveSnap.val().data;
    if (typeof raw === 'string') {
      const parsed = JSON.parse(raw);
      const s = parsed && (parsed.save || parsed);
      if (s && typeof s.wallet === 'number') balance = Math.min(1000000, Math.max(0, Math.floor(s.wallet)));
      if (s && typeof s.jackpotPool === 'number') {
        jackpotPool = Math.min(5000000, Math.max(core.JACKPOT_BASE, Math.floor(s.jackpotPool)));
      }
    }
  } catch (_) { /* 이전 실패 시 기본값으로 시작 */ }
  const wallet = {
    balance, jackpotPool, jackpotPaidTotal: 0, jackpotWins: 0,
    appliedHands: {}, version: 1, migratedAt: Date.now(), updatedAt: Date.now(),
  };
  const tx = await ref.transaction((cur) => (cur ? undefined : wallet));
  return tx.snapshot.val();
}

exports.getWallet = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const w = await ensureWallet(uid);
  return {
    balance: w.balance, jackpotPool: w.jackpotPool,
    jackpotPaidTotal: w.jackpotPaidTotal || 0, jackpotWins: w.jackpotWins || 0,
    version: w.version || 0,
  };
});

exports.startHand = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const data = request.data || {};
  const roomCode = cleanCode(data.roomCode);
  const mode = data.mode === 2 ? 2 : 3;
  const requestId = String(data.requestId || '').slice(0, 64);
  if (!requestId) throw new HttpsError('invalid-argument', 'requestId가 필요합니다.');

  /* 같은 요청 재시도는 같은 handId를 돌려준다(중복 배분 방지) */
  const reqRef = db.ref('roomServerState/' + roomCode + '/requests/' + requestId);
  const existing = await reqRef.once('value');
  if (existing.exists()) {
    const handId = existing.val();
    const meta = (await db.ref('serverHands/' + handId).once('value')).val();
    if (meta) return { handId, seedHash: meta.seedHash, duplicate: true };
  }

  const roomSnap = await db.ref('rooms/' + roomCode).once('value');
  const room = roomSnap.val();
  if (!room || !room.players || !room.players[uid]) {
    throw new HttpsError('permission-denied', '방 멤버만 판을 시작할 수 있습니다.');
  }
  if (room.hostUid !== uid) {
    throw new HttpsError('permission-denied', '방장만 서버 배분을 요청할 수 있습니다.');
  }
  const playerUids = Array.isArray(data.playerUids) ? data.playerUids.map(String).slice(0, 8) : [];
  if (playerUids.length < 2) throw new HttpsError('invalid-argument', '플레이어가 부족합니다.');
  /* 실제 플레이어는 방 멤버여야 한다. AI 좌석(ai- 접두)은 방장이 대신 선언한다. */
  for (const pid of playerUids) {
    if (!pid.startsWith('ai-') && !room.players[pid]) {
      throw new HttpsError('permission-denied', '방 멤버가 아닌 플레이어가 포함됐습니다.');
    }
  }
  const humanUids = playerUids.filter((p) => !p.startsWith('ai-'));
  const roomKind = (room.settings && room.settings.roomKind) || '';
  const friendRoom = core.isFriendRoom({
    roomKind, isPrivate: !!room.isPrivate, humanCount: humanUids.length,
  });

  /* AI 칩 장부: 최초 1회만 방장 신고값(상한 300,000)으로 열고, 이후에는 서버 장부가 기준.
   * AI 투입금을 부풀려 판돈을 만드는 것을 서버 장부 잔액 상한으로 막는다(대출 허용 없음). */
  const aiLedgerRef = db.ref('roomServerState/' + roomCode + '/aiChips');
  const aiLedger = (await aiLedgerRef.once('value')).val() || {};
  const declaredAiChips = (data.aiChips && typeof data.aiChips === 'object') ? data.aiChips : {};
  for (const pid of playerUids) {
    if (pid.startsWith('ai-') && typeof aiLedger[pid] !== 'number') {
      aiLedger[pid] = Math.min(300000, Math.max(0, Math.floor(Number(declaredAiChips[pid]) || 100000)));
    }
  }
  await aiLedgerRef.set(aiLedger);

  const handId = db.ref('serverHands').push().key;
  const seed = core.generateSeed();
  const hash = core.seedHash(handId, seed);
  const { deckIds, hands } = core.dealFromSeed(seed, playerUids, mode);
  const now = Date.now();

  const updates = {};
  updates['serverHands/' + handId] = {
    roomCode, roomKind: roomKind || null, friendRoom, mode,
    playerUids, humanUids,
    participants: Object.fromEntries(humanUids.map((u) => [u, true])),
    seedHash: hash, status: 'dealt',
    createdAt: now, createdBy: uid,
  };
  updates['serverSecrets/' + handId] = {
    seed, deckIds,
    hands: Object.fromEntries(Object.entries(hands).map(([k, cards]) => [k, cards.map((c) => c.id)])),
  };
  /* 내 패는 본인만 읽기(private 규칙). AI 패는 방장 응답으로만 전달한다. */
  for (const pid of humanUids) {
    updates['rooms/' + roomCode + '/private/' + pid] = {
      cards: hands[pid], chosen: null, handId, updatedAt: now,
    };
  }
  updates['roomServerState/' + roomCode + '/requests/' + requestId] = handId;
  updates['roomServerState/' + roomCode + '/activeHandId'] = handId;
  await db.ref().update(updates);

  const aiHands = {};
  for (const pid of playerUids) if (pid.startsWith('ai-')) aiHands[pid] = hands[pid];
  /* 내 패는 본인만: 방장에게도 다른 실제 플레이어의 패는 돌려주지 않는다.
   * 각자 private/{uid}로 자기 패만 읽고, 공개 시점에 선택한 조합만 액션으로 알린다.
   * AI 패만 방장이 대신 진행하므로 방장 응답에 포함한다. */
  return { handId, seedHash: hash, friendRoom, aiHands, myHand: hands[uid], duplicate: false };
});

exports.settleHand = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const data = request.data || {};
  const handId = cleanHandId(data.handId);

  const metaSnap = await db.ref('serverHands/' + handId).once('value');
  const meta = metaSnap.val();
  if (!meta) throw new HttpsError('not-found', '없는 판입니다.');
  if (!meta.humanUids.includes(uid)) {
    throw new HttpsError('permission-denied', '참가자만 정산을 요청할 수 있습니다.');
  }
  /* 이미 정산된 판이면 저장된 결과를 그대로 돌려준다(중복 지급 금지).
   * 참가자 확인을 먼저 해 handId를 아는 제3자가 결과를 읽지 못하게 한다. */
  const settleRef = db.ref('settlements/' + handId);
  const prev = await settleRef.once('value');
  if (prev.exists() && prev.val().status === 'settled') {
    return { ...prev.val().result, duplicate: true };
  }
  const secret = (await db.ref('serverSecrets/' + handId).once('value')).val();
  if (!secret) throw new HttpsError('failed-precondition', '판 비밀 정보가 없습니다.');

  /* 실제 플레이어의 주장은 본인이 submitClaim으로 제출한 것만 쓴다.
   * 방장이 남의 다이·투입금·선택을 지어내 지갑을 옮길 수 없다.
   * AI 좌석 주장만 방장 호출에 실어 보낸다. */
  const submitted = (await db.ref('serverClaims/' + handId).once('value')).val() || {};
  const aiClaims = Array.isArray(data.aiPlayers) ? data.aiPlayers : [];
  const claimByUid = {};
  for (const pid of meta.humanUids) {
    if (!submitted[pid]) {
      throw new HttpsError('failed-precondition', '아직 전원 정산 제출이 끝나지 않았습니다: ' + pid);
    }
    claimByUid[pid] = submitted[pid];
  }
  for (const c of aiClaims) {
    const pid = String(c.uid || '');
    if (pid.startsWith('ai-') && meta.playerUids.includes(pid)) claimByUid[pid] = c;
  }
  for (const pid of meta.playerUids) {
    if (!claimByUid[pid]) throw new HttpsError('failed-precondition', '정산 주장이 없습니다: ' + pid);
  }
  /* 베팅 중 recordBet으로 잠긴 투입금·다이는 정산 때 되돌릴 수 없다.
   * 진 뒤에 다이·투입금 0으로 신고해 손실을 피하는 것을 막는다. */
  const locked = (await db.ref('serverBetLocks/' + handId).once('value')).val() || {};
  for (const pid of meta.humanUids) {
    const lock = locked[pid];
    if (!lock) {
      throw new HttpsError('failed-precondition', '베팅 중 투입금 잠금 기록이 없습니다: ' + pid);
    }
    claimByUid[pid].stake = Math.max(
      Math.max(0, Math.floor(Number(claimByUid[pid].stake) || 0)),
      Math.max(0, Math.floor(Number(lock.stake) || 0)));
    if (lock.folded) claimByUid[pid].folded = true;
  }
  const aiLedger = (await db.ref('roomServerState/' + meta.roomCode + '/aiChips').once('value')).val() || {};
  for (const pid of meta.playerUids) {
    if (!pid.startsWith('ai-')) continue;
    const cap = Math.max(0, Math.floor(Number(aiLedger[pid]) || 0));
    if (Math.floor(Number(claimByUid[pid].stake) || 0) > cap) {
      throw new HttpsError('invalid-argument', 'AI 투입금이 서버 장부 한도를 넘습니다: ' + pid);
    }
  }
  const carrySnap = await db.ref('roomServerState/' + meta.roomCode + '/carryPot').once('value');
  const carryIn = Math.max(0, Math.floor(Number(carrySnap.val()) || 0));

  let computed;
  try {
    computed = core.computeSettlement({
      roomKind: meta.roomKind, isPrivate: meta.friendRoom && !meta.roomKind,
      humanCount: meta.humanUids.length,
      /* 판돈은 클라이언트 신고를 믿지 않고 본인 제출 투입금 합+이월분으로 계산한다 */
      potAwarded: meta.playerUids.reduce(
        (sum, pid) => sum + Math.max(0, Math.floor(Number(claimByUid[pid].stake) || 0)), 0) + carryIn,
      carryIn,
      players: meta.playerUids.map((pid) => {
        const claim = claimByUid[pid] || {};
        return {
          uid: pid,
          isAI: pid.startsWith('ai-'),
          folded: !!claim.folded,
          stake: claim.stake,
          chosenIds: Array.isArray(claim.chosenIds) ? claim.chosenIds.map(String) : [],
          chosenKey: claim.chosenKey ? String(claim.chosenKey) : null,
          openOrder: Number(claim.openOrder) || 0,
          cards: (secret.hands[pid] || []).map(core.cardFromId).filter(Boolean),
        };
      }),
    });
  } catch (e) {
    throw new HttpsError('invalid-argument', '정산 검증 실패: ' + e.message);
  }
  /* 친구 방 여부는 시작 시점에 서버가 확정한 값을 쓴다(정산 때 바꿀 수 없음) */
  computed.friendRoom = !!meta.friendRoom;

  /* 선점: 동시 요청 중 하나만 applying 상태로 들어간다. 나머지는 결과 대기 후 반환. */
  const claimTx = await settleRef.transaction((cur) => {
    if (cur && (cur.status === 'settled' || cur.status === 'applying')) return undefined;
    return { status: 'applying', handId, roomCode: meta.roomCode, claimedBy: uid, claimedAt: Date.now(), computed };
  });
  if (!claimTx.committed) {
    const cur = (await settleRef.once('value')).val();
    if (cur && cur.status === 'settled') return { ...cur.result, duplicate: true };
    throw new HttpsError('aborted', '다른 요청이 정산 중입니다. 잠시 뒤 다시 요청하세요.');
  }

  /* 실제 플레이어 지갑에만 반영(AI 제외). appliedHands 마커로 재시도해도 한 번만. */
  const walletResults = {};
  for (const pid of meta.humanUids) {
    await ensureWallet(pid);
    const isWinner = computed.winnerUid === pid;
    const walletRef = db.ref('wallets/' + pid);
    let jackpot = null;
    const tx = await walletRef.transaction((cur) => {
      if (!cur) return cur;
      jackpot = core.jackpotTransition(cur.jackpotPool, {
        pot: computed.potAwarded, won: isWinner,
        key: isWinner ? computed.winnerKey : null,
        friendRoom: computed.friendRoom,
      });
      /* 다시하기(이월) 판은 잭팟 적립·지급 모두 하지 않는다(클라이언트와 동일) */
      if (computed.restart) jackpot = null;
      const out = core.applyToWallet(cur, handId, computed.deltas[pid] || 0, jackpot);
      return { ...out.wallet, updatedAt: Date.now() };
    });
    const w = tx.snapshot.val() || {};
    walletResults[pid] = {
      balance: w.balance, jackpotPool: w.jackpotPool,
      jackpotPayout: jackpot && !computed.restart ? jackpot.payout : 0,
      jackpotBlocked: jackpot ? jackpot.blocked : '',
    };
  }

  const result = {
    handId, roomCode: meta.roomCode, friendRoom: computed.friendRoom,
    winnerUid: computed.winnerUid, winnerKey: computed.winnerKey, winnerName: computed.winnerName,
    potAwarded: computed.potAwarded, restart: computed.restart, carryOut: computed.carryOut,
    deltas: computed.deltas, scores: computed.scores, wallets: walletResults,
    seedHash: meta.seedHash, settledAt: Date.now(), duplicate: false,
  };
  const updates = {};
  updates['settlements/' + handId] = {
    status: 'settled', handId, roomCode: meta.roomCode,
    humanUids: meta.humanUids,
    participants: Object.fromEntries(meta.humanUids.map((u) => [u, true])),
    result, settledAt: result.settledAt,
  };
  updates['serverHands/' + handId + '/status'] = 'settled';
  for (const pid of meta.playerUids) {
    if (pid.startsWith('ai-')) {
      updates['roomServerState/' + meta.roomCode + '/aiChips/' + pid] =
        Math.max(0, Math.floor(Number(aiLedger[pid]) || 0) + (computed.deltas[pid] || 0));
    }
  }
  updates['roomServerState/' + meta.roomCode + '/carryPot'] = computed.carryOut || 0;
  updates['roomServerState/' + meta.roomCode + '/activeHandId'] = null;
  await db.ref().update(updates);
  return result;
});

exports.submitClaim = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const data = request.data || {};
  const handId = cleanHandId(data.handId);
  const meta = (await db.ref('serverHands/' + handId).once('value')).val();
  if (!meta) throw new HttpsError('not-found', '없는 판입니다.');
  if (!meta.humanUids.includes(uid)) {
    throw new HttpsError('permission-denied', '참가자만 제출할 수 있습니다.');
  }
  const settled = (await db.ref('settlements/' + handId + '/status').once('value')).val();
  if (settled === 'settled') return { ok: true, alreadySettled: true };
  const stake = Math.max(0, Math.floor(Number(data.stake) || 0));
  if (stake > core.MAX_STAKE_PER_PLAYER) throw new HttpsError('invalid-argument', '투입금이 너무 큽니다.');
  const chosenIds = Array.isArray(data.chosenIds) ? data.chosenIds.map(String).slice(0, 3) : [];
  if (!chosenIds.every(core.isValidCardId)) throw new HttpsError('invalid-argument', '선택 패가 올바르지 않습니다.');
  await db.ref('serverClaims/' + handId + '/' + uid).set({
    folded: !!data.folded, stake, chosenIds,
    chosenKey: data.chosenKey ? String(data.chosenKey).slice(0, 32) : null,
    openOrder: Math.max(0, Math.floor(Number(data.openOrder) || 0)),
    submittedAt: Date.now(),
  });
  return { ok: true };
});

exports.recordBet = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const data = request.data || {};
  const handId = cleanHandId(data.handId);
  const meta = (await db.ref('serverHands/' + handId).once('value')).val();
  if (!meta) throw new HttpsError('not-found', '없는 판입니다.');
  if (!meta.humanUids.includes(uid)) {
    throw new HttpsError('permission-denied', '참가자만 기록할 수 있습니다.');
  }
  const stake = Math.min(core.MAX_STAKE_PER_PLAYER, Math.max(0, Math.floor(Number(data.stake) || 0)));
  await db.ref('serverBetLocks/' + handId + '/' + uid).transaction((cur) => ({
    stake: Math.max(stake, Math.floor(Number(cur && cur.stake) || 0)),
    folded: !!((cur && cur.folded) || data.folded),
    updatedAt: Date.now(),
  }));
  return { ok: true };
});

exports.revealSeed = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const handId = cleanHandId((request.data || {}).handId);
  const meta = (await db.ref('serverHands/' + handId).once('value')).val();
  if (!meta) throw new HttpsError('not-found', '없는 판입니다.');
  if (!meta.humanUids.includes(uid)) {
    throw new HttpsError('permission-denied', '참가자만 씨앗을 확인할 수 있습니다.');
  }
  if (meta.status !== 'settled') {
    throw new HttpsError('failed-precondition', '정산이 끝난 판만 씨앗을 공개합니다.');
  }
  const secret = (await db.ref('serverSecrets/' + handId).once('value')).val();
  await db.ref('serverHands/' + handId).update({ revealedAt: Date.now() });
  return { handId, seed: secret.seed, seedHash: meta.seedHash, deckIds: secret.deckIds };
});
