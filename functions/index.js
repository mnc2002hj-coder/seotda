'use strict';
/*
 * 요괴섯다 Cloud Functions (2세대, asia-southeast1 — RTDB와 같은 리전)
 *
 * ⚠️ 배포 전 확인: Cloud Functions 배포에는 Firebase Blaze(종량제) 요금제가 필요합니다.
 *    Spark(무료) 요금제에서는 배포 자체가 막힙니다. 요금제 확인·예산 알림 설정 전에는
 *    배포하지 마세요. 자세한 순서는 docs/server-settlement-checklist.md 참고.
 *
 * 함수
 * - startHand        : 서버 셔플. 씨앗 해시 공개, 패는 private/{uid}에 본인만 읽게 배분.
 *                      참가자 중복·임의 AI uid·settings mode/seats를 검증하고,
 *                      지갑 스냅샷과 베팅 원장 상한을 서버가 고정한다.
 * - recordBet        : 베팅 증분(amountDelta)만 원장에 쌓는다. 정산 주장의 stake는
 *                      신뢰하지 않는다. clientSeq 멱등, 다이 뒤 투입·상한 초과 거부.
 * - submitClaim      : 본인 패 선택(chosenIds)만 제출. stake/folded/openOrder는
 *                      클라이언트 값을 받지 않고 원장·좌석 순서로 서버가 계산한다.
 * - settleHand       : handId당 한 번만 정산(멱등). 원장 투입금으로 판돈을 계산하고
 *                      비밀 패로 승자·델타·잭팟을 다시 계산해 wallets에 반영한다.
 *                      applying 상태가 오래되면 저장된 계산으로 이어서 복구한다.
 * - revealSeed       : 정산 끝난 판의 씨앗 공개(셔플 검증용).
 * - getWallet        : 내 서버 지갑 조회(없으면 고정 초기값으로 생성).
 * - registerQuickJoin: 빠른 대전 매칭 등록. 등록된 상대만 quick 경쟁 보상 대상이다.
 * - deleteAccount    : 최근 재인증 후 서버 기록과 인증 계정을 함께 지운다.
 *
 * RTDB 경로
 * - serverHands/{handId}    공개 메타(씨앗 해시·방·종류·상태). 클라이언트 쓰기 금지.
 * - serverSecrets/{handId}  씨앗·덱·전원 패. 클라이언트 읽기/쓰기 전면 금지.
 * - serverBetLedger/{handId} 베팅 원장. 클라이언트 접근 금지.
 * - serverClaims/{handId}   패 선택 제출. 클라이언트 접근 금지.
 * - settlements/{handId}    정산 원본. 참가자만 읽기, 클라이언트 쓰기 금지.
 * - wallets/{uid}           자본금·빚·개인 잭팟. 본인만 읽기, 클라이언트 쓰기 금지.
 * - roomServerState/{code}/sessions/{sessionId}
 *                           방 세션별 이월 판돈·AI 장부·매칭 등록. 클라이언트 접근 금지.
 *                           방 번호가 재사용돼도 createdAt이 다르면 세션이 분리된다.
 * 규칙 초안은 database.rules.server.json 참고(배포 후에만 게시).
 */
const crypto = require('node:crypto');
const { onCall, HttpsError } = require('firebase-functions/v2/https');
const { setGlobalOptions } = require('firebase-functions/v2');
const admin = require('firebase-admin');
const core = require('./lib/core');

setGlobalOptions({ region: 'asia-southeast1', maxInstances: 10 });
admin.initializeApp();
const db = admin.database();

const CALL_OPTS = { cors: true, timeoutSeconds: 30, memory: '256MiB' };
const APPLYING_LEASE_MS = 60 * 1000; /* applying 선점 유효 시간. 지나면 복구 가능 */
const HAND_MAX_AGE_MS = 30 * 60 * 1000;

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
function sessionIdFor(roomCode, room) {
  const createdAt = Math.floor(Number(room && room.createdAt) || 0);
  return crypto.createHash('sha256')
    .update(roomCode + ':' + createdAt).digest('hex').slice(0, 24);
}
function sessionRef(roomCode, sessionId) {
  return db.ref('roomServerState/' + roomCode + '/sessions/' + sessionId);
}

/* 지갑이 없으면 고정 초기값으로만 만든다. cloudSaves(클라이언트 저장본)에서
 * 이전하지 않으므로 부풀린 저장본이 서버 자본금이 될 수 없다. */
async function ensureWallet(uid) {
  const ref = db.ref('wallets/' + uid);
  const snap = await ref.once('value');
  if (snap.exists()) return snap.val();
  const now = Date.now();
  const wallet = {
    balance: core.INITIAL_BALANCE, debt: 0,
    jackpotPool: core.JACKPOT_BASE, jackpotPaidTotal: 0, jackpotWins: 0,
    appliedHands: {}, version: 1, createdAt: now, updatedAt: now,
  };
  const tx = await ref.transaction((cur) => (cur ? undefined : wallet));
  return tx.snapshot.val();
}
function walletView(w) {
  return {
    balance: Math.max(0, Math.floor(Number(w && w.balance) || 0)),
    debt: Math.max(0, Math.floor(Number(w && w.debt) || 0)),
    jackpotPool: w && typeof w.jackpotPool === 'number' ? w.jackpotPool : core.JACKPOT_BASE,
    jackpotPaidTotal: (w && w.jackpotPaidTotal) || 0,
    jackpotWins: (w && w.jackpotWins) || 0,
    version: (w && w.version) || 0,
  };
}

exports.getWallet = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  return walletView(await ensureWallet(uid));
});

/* 빠른 대전 매칭 등록: 공개 quick 방에 매칭으로 들어온 상대만 기록한다.
 * 방 번호·초대·목록으로 들어온 사람은 등록이 없어 친구 방으로 취급된다. */
exports.registerQuickJoin = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const roomCode = cleanCode((request.data || {}).roomCode);
  const room = (await db.ref('rooms/' + roomCode).once('value')).val();
  if (!room) throw new HttpsError('not-found', '없는 방입니다.');
  let settings;
  try { settings = core.validateRoomSettings(room.settings); } catch (_) {
    throw new HttpsError('failed-precondition', '방 설정이 올바르지 않습니다.');
  }
  if (settings.roomKind !== 'quick' || room.isPrivate) {
    throw new HttpsError('failed-precondition', '빠른 대전 방이 아닙니다.');
  }
  if (room.hostUid === uid) return { ok: true, host: true };
  const sid = sessionIdFor(roomCode, room);
  await sessionRef(roomCode, sid).child('matchmaking/' + uid)
    .set({ joinedAt: Date.now() });
  return { ok: true };
});

exports.startHand = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const data = request.data || {};
  const roomCode = cleanCode(data.roomCode);
  let mode;
  try { mode = core.validateHandMode(data.mode); } catch (_) {
    throw new HttpsError('invalid-argument', '카드 장수가 올바르지 않습니다.');
  }
  const requestId = String(data.requestId || '').slice(0, 64);
  if (!/^[A-Za-z0-9_-]{8,64}$/.test(requestId)) {
    throw new HttpsError('invalid-argument', 'requestId가 올바르지 않습니다.');
  }
  const round = Math.floor(Number(data.round) || 0);
  if (round < 1 || round > 10000) throw new HttpsError('invalid-argument', 'round가 올바르지 않습니다.');

  const room = (await db.ref('rooms/' + roomCode).once('value')).val();
  if (!room || !room.players || !room.players[uid]) {
    throw new HttpsError('permission-denied', '방 멤버만 판을 시작할 수 있습니다.');
  }
  if (room.hostUid !== uid) {
    throw new HttpsError('permission-denied', '방장만 서버 배분을 요청할 수 있습니다.');
  }
  let settings;
  try { settings = core.validateRoomSettings(room.settings); } catch (e) {
    throw new HttpsError('failed-precondition', '방 설정 검증 실패: ' + e.message);
  }
  let parsed;
  try { parsed = core.validatePlayerUids(data.playerUids, settings.seats); } catch (e) {
    throw new HttpsError('invalid-argument', '참가자 검증 실패: ' + e.message);
  }
  const { playerUids, humanUids, aiUids } = parsed;
  if (!humanUids.includes(uid)) {
    throw new HttpsError('permission-denied', '방장이 참가자에 없습니다.');
  }
  for (const pid of humanUids) {
    const entry = room.players[pid];
    if (!entry || entry.leftIntentionally) {
      throw new HttpsError('permission-denied', '방 멤버가 아닌 플레이어가 포함됐습니다.');
    }
  }
  const dealerUid = String(data.dealerUid || uid);
  if (!playerUids.includes(dealerUid)) {
    throw new HttpsError('invalid-argument', '딜러가 참가자가 아닙니다.');
  }

  const sid = sessionIdFor(roomCode, room);
  const sRef = sessionRef(roomCode, sid);

  /* 같은 요청 재시도는 같은 handId를 돌려준다(중복 배분 방지) */
  const existingReq = await sRef.child('requests/' + requestId).once('value');
  if (existingReq.exists()) {
    const handId = existingReq.val();
    const meta = (await db.ref('serverHands/' + handId).once('value')).val();
    if (meta) return { handId, seedHash: meta.seedHash, friendRoom: meta.friendRoom, duplicate: true };
  }
  /* 같은 라운드 판이 이미 있으면 중복 배분하지 않는다 */
  const activeHandId = (await sRef.child('activeHandId').once('value')).val();
  if (activeHandId) {
    const activeMeta = (await db.ref('serverHands/' + activeHandId).once('value')).val();
    if (activeMeta && activeMeta.status === 'dealt' && activeMeta.round === round) {
      return { handId: activeHandId, seedHash: activeMeta.seedHash, friendRoom: activeMeta.friendRoom, duplicate: true };
    }
    if (activeMeta && activeMeta.status === 'dealt' && round < activeMeta.round) {
      throw new HttpsError('failed-precondition', '이전 판이 아직 끝나지 않았습니다.');
    }
  }

  /* 방 종류 최초 기록과 비교: 생성 뒤 quick으로 바꾼 방은 친구 방으로 고정 */
  const firstKindRef = sRef.child('firstRoomKind');
  const firstKind = (await firstKindRef.once('value')).val();
  if (!firstKind) await firstKindRef.set(settings.roomKind);
  const roomKindChanged = !!firstKind && firstKind !== settings.roomKind
    && settings.roomKind !== 'friend';

  const matchmaking = (await sRef.child('matchmaking').once('value')).val() || {};
  const matchmadeVerified = humanUids.every((u) => u === room.hostUid || !!matchmaking[u]);
  const friendRoom = core.isFriendRoom({
    roomKind: settings.roomKind, isPrivate: !!room.isPrivate,
    humanCount: humanUids.length, roomKindChanged, matchmadeVerified,
  });

  /* 지갑 스냅샷: 투입 상한은 잔액-빚+대출 한도. 정산 때 잔액과 대조한다. */
  const walletSnapshots = {};
  const stakeCaps = {};
  for (const pid of humanUids) {
    const w = walletView(await ensureWallet(pid));
    walletSnapshots[pid] = w;
    stakeCaps[pid] = Math.max(0, w.balance - w.debt) + core.LOAN_MAX;
  }
  /* AI 장부: 고정 좌석(ai-seat-1..4)만, 최초 1회 고정 초기값으로 연다.
   * 방장이 신고한 칩이나 새 AI uid로 장부를 재발급받을 수 없다. */
  const aiLedger = (await sRef.child('aiChips').once('value')).val() || {};
  for (const pid of aiUids) {
    if (typeof aiLedger[pid] !== 'number') aiLedger[pid] = core.INITIAL_AI_CHIPS;
    stakeCaps[pid] = Math.max(0, Math.floor(aiLedger[pid])) + core.LOAN_MAX;
  }
  const carryIn = Math.max(0, Math.floor(Number((await sRef.child('carryPot').once('value')).val()) || 0));

  const handId = db.ref('serverHands').push().key;
  const seed = core.generateSeed();
  const hash = core.seedHash(handId, seed);
  const { deckIds, hands } = core.dealFromSeed(seed, playerUids, mode);
  const now = Date.now();
  const revealOrder = core.revealOrderFor(playerUids, dealerUid);

  const updates = {};
  updates['serverHands/' + handId] = {
    roomCode, sessionId: sid, roomKind: settings.roomKind, friendRoom, mode, round,
    seats: settings.seats, dealerUid, revealOrder,
    playerUids, humanUids, aiUids,
    participants: Object.fromEntries(humanUids.map((u) => [u, true])),
    walletSnapshots, stakeCaps, carryIn,
    seedHash: hash, status: 'dealt',
    createdAt: now, createdBy: uid, hostUid: uid,
  };
  updates['serverSecrets/' + handId] = {
    seed, deckIds,
    hands: Object.fromEntries(Object.entries(hands).map(([k, cards]) => [k, cards.map((c) => c.id)])),
  };
  updates['serverBetLedger/' + handId] = {
    ...core.emptyBetLedger(playerUids), createdAt: now, updatedAt: now,
  };
  /* 내 패는 본인만 읽기(private 규칙). AI 패는 방장 응답으로만 전달한다. */
  for (const pid of humanUids) {
    updates['rooms/' + roomCode + '/private/' + pid] = {
      cards: hands[pid], chosen: null, handId, updatedAt: now,
    };
  }
  updates['roomServerState/' + roomCode + '/sessions/' + sid + '/aiChips'] = aiLedger;
  updates['roomServerState/' + roomCode + '/sessions/' + sid + '/requests/' + requestId] = handId;
  updates['roomServerState/' + roomCode + '/sessions/' + sid + '/activeHandId'] = handId;
  await db.ref().update(updates);

  const aiHands = {};
  for (const pid of aiUids) aiHands[pid] = hands[pid];
  const stacks = {};
  for (const pid of humanUids) stacks[pid] = walletSnapshots[pid].balance;
  for (const pid of aiUids) stacks[pid] = Math.max(0, Math.floor(aiLedger[pid]));
  return {
    handId, seedHash: hash, friendRoom, aiHands, myHand: hands[uid],
    stacks, carryIn, revealOrder, duplicate: false,
  };
});

async function loadHand(handId, uid) {
  const meta = (await db.ref('serverHands/' + handId).once('value')).val();
  if (!meta) throw new HttpsError('not-found', '없는 판입니다.');
  if (!meta.humanUids.includes(uid)) {
    throw new HttpsError('permission-denied', '참가자만 요청할 수 있습니다.');
  }
  return meta;
}
function assertHandOpen(meta) {
  if (meta.status !== 'dealt') {
    throw new HttpsError('failed-precondition', '이미 끝난 판입니다.');
  }
  if (Date.now() - (meta.createdAt || 0) > HAND_MAX_AGE_MS) {
    throw new HttpsError('failed-precondition', '판 유효 시간이 지났습니다.');
  }
}

exports.recordBet = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const data = request.data || {};
  const handId = cleanHandId(data.handId);
  const meta = await loadHand(handId, uid);
  assertHandOpen(meta);
  const settled = (await db.ref('settlements/' + handId + '/status').once('value')).val();
  if (settled) throw new HttpsError('failed-precondition', '정산이 시작된 판입니다.');

  /* 본인 투입은 본인만, AI 좌석 투입은 방장만 기록한다. 남의 투입금은 못 바꾼다. */
  const targetUid = String(data.targetUid || uid);
  if (!meta.playerUids.includes(targetUid)) {
    throw new HttpsError('invalid-argument', '참가자가 아닙니다.');
  }
  if (core.isAiUid(targetUid)) {
    if (meta.hostUid !== uid) throw new HttpsError('permission-denied', 'AI 투입은 방장만 기록합니다.');
  } else if (targetUid !== uid) {
    throw new HttpsError('permission-denied', '본인 투입만 기록할 수 있습니다.');
  }
  /* 패 선택을 제출한 뒤에는 투입금을 바꿀 수 없다 */
  const claim = (await db.ref('serverClaims/' + handId + '/' + targetUid).once('value')).val();
  if (claim) throw new HttpsError('failed-precondition', '선택 제출 뒤에는 투입금을 바꿀 수 없습니다.');

  const cap = Math.max(0, Math.floor(Number(meta.stakeCaps && meta.stakeCaps[targetUid]) || 0));
  const ledgerRef = db.ref('serverBetLedger/' + handId);
  let failure = null;
  let duplicate = false;
  const tx = await ledgerRef.transaction((cur) => {
    if (!cur) { failure = 'ledger-missing'; return undefined; }
    /* 구버전 stake 신고 호환: 목표 총액이 오면 증분으로 바꿔 적용한다 */
    let delta = data.amountDelta;
    if (delta == null && data.stake != null) {
      delta = Math.max(0, Math.floor(Number(data.stake) || 0) - (cur.stakes[targetUid] || 0));
    }
    try {
      const out = core.applyBetEvent(cur, {
        uid: targetUid, clientSeq: data.clientSeq, amountDelta: delta, folded: !!data.folded,
      }, cap);
      duplicate = out.duplicate;
      return { ...out.ledger, createdAt: cur.createdAt || Date.now(), updatedAt: Date.now() };
    } catch (e) {
      failure = e.message;
      return undefined;
    }
  });
  if (failure) throw new HttpsError('invalid-argument', '베팅 기록 거부: ' + failure);
  const ledger = tx.snapshot.val() || {};
  return {
    ok: true, duplicate,
    stake: (ledger.stakes && ledger.stakes[targetUid]) || 0,
    folded: !!(ledger.folded && ledger.folded[targetUid]),
    totalPot: ledger.totalPot || 0,
  };
});

exports.submitClaim = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const data = request.data || {};
  const handId = cleanHandId(data.handId);
  const meta = await loadHand(handId, uid);
  assertHandOpen(meta);
  const settled = (await db.ref('settlements/' + handId + '/status').once('value')).val();
  if (settled === 'settled') return { ok: true, alreadySettled: true };
  if (settled === 'applying') throw new HttpsError('failed-precondition', '정산이 시작된 판입니다.');

  const chosenIds = Array.isArray(data.chosenIds) ? data.chosenIds.map(String).slice(0, 3) : [];
  if (!chosenIds.every(core.isValidCardId)) {
    throw new HttpsError('invalid-argument', '선택 패가 올바르지 않습니다.');
  }
  if (new Set(chosenIds).size !== chosenIds.length) {
    throw new HttpsError('invalid-argument', '선택 패가 중복됐습니다.');
  }
  const secret = (await db.ref('serverSecrets/' + handId).once('value')).val();
  const myCards = ((secret && secret.hands && secret.hands[uid]) || []).map(core.cardFromId).filter(Boolean);
  const myIds = new Set(myCards.map((c) => c.id));
  if (!chosenIds.every((id) => myIds.has(id))) {
    throw new HttpsError('invalid-argument', '내 패에 없는 선택입니다.');
  }
  const chosenKey = data.chosenKey ? String(data.chosenKey).slice(0, 32) : null;
  if (chosenIds.length) {
    const ok = core.optionsFor(myCards).some((o) =>
      o.pair.map((c) => c.id).sort().join(',') === chosenIds.slice().sort().join(',')
      && (!chosenKey || o.key === chosenKey));
    if (!ok) throw new HttpsError('invalid-argument', '족보 선택이 올바르지 않습니다.');
  }
  /* stake/folded/openOrder는 받지 않는다. 원장과 좌석 순서로 서버가 계산한다.
   * 첫 제출로 고정해 공개 뒤 선택을 바꾸지 못하게 한다. */
  const ref = db.ref('serverClaims/' + handId + '/' + uid);
  const tx = await ref.transaction((cur) => (cur ? undefined : {
    chosenIds, chosenKey, submittedAt: Date.now(),
  }));
  return { ok: true, duplicate: !tx.committed };
});

/* 정산 적용: 지갑·AI 장부·이월·랭킹 반영. 멱등이라 복구 재실행해도 안전하다. */
async function applySettlement(meta, computed, handId) {
  const walletResults = {};
  for (const pid of meta.humanUids) {
    await ensureWallet(pid);
    const isWinner = computed.winnerUid === pid;
    let jackpot = null;
    let appliedInfo = null;
    const tx = await db.ref('wallets/' + pid).transaction((cur) => {
      if (!cur) return cur;
      /* 잭팟 기준은 승자가 실제로 받는 판돈(jackpotPot). 다시하기는 적립·지급 없음 */
      jackpot = computed.restart ? null : core.jackpotTransition(cur.jackpotPool, {
        pot: computed.jackpotPot, won: isWinner,
        key: isWinner ? computed.winnerKey : null,
        friendRoom: computed.friendRoom,
      });
      const out = core.applyToWallet(cur, handId, computed.deltas[pid] || 0, jackpot);
      appliedInfo = out;
      return { ...out.wallet, updatedAt: Date.now() };
    });
    const w = walletView(tx.snapshot.val());
    walletResults[pid] = {
      ...w,
      jackpotPayout: appliedInfo && appliedInfo.applied && jackpot ? jackpot.payout : 0,
      jackpotBlocked: jackpot ? jackpot.blocked : '',
    };
  }

  const result = {
    handId, roomCode: meta.roomCode, friendRoom: computed.friendRoom,
    winnerUid: computed.winnerUid, winnerKey: computed.winnerKey, winnerName: computed.winnerName,
    potAwarded: computed.potAwarded, jackpotPot: computed.jackpotPot,
    restart: computed.restart, carryOut: computed.carryOut,
    deltas: computed.deltas, scores: computed.scores, wallets: walletResults,
    seedHash: meta.seedHash, settledAt: Date.now(), duplicate: false,
  };
  const sPath = 'roomServerState/' + meta.roomCode + '/sessions/' + meta.sessionId;
  const updates = {};
  updates['settlements/' + handId] = {
    status: 'settled', handId, roomCode: meta.roomCode,
    humanUids: meta.humanUids,
    participants: Object.fromEntries(meta.humanUids.map((u) => [u, true])),
    result, settledAt: result.settledAt,
  };
  updates['serverHands/' + handId + '/status'] = 'settled';
  /* AI 장부는 세션 안에서만 이어진다. 빚은 음수로 남겨 재발급을 막는다. */
  const aiLedger = (await db.ref(sPath + '/aiChips').once('value')).val() || {};
  for (const pid of meta.aiUids || []) {
    const before = typeof aiLedger[pid] === 'number' ? aiLedger[pid] : core.INITIAL_AI_CHIPS;
    updates[sPath + '/aiChips/' + pid] = Math.floor(before) + (computed.deltas[pid] || 0);
  }
  updates[sPath + '/carryPot'] = computed.carryOut || 0;
  updates[sPath + '/activeHandId'] = null;
  await db.ref().update(updates);

  /* 랭킹은 서버만 쓴다. 자본금은 서버 지갑, 승수는 경쟁 판 승리만 올린다. */
  const room = (await db.ref('rooms/' + meta.roomCode).once('value')).val() || {};
  for (const pid of meta.humanUids) {
    const ref = db.ref('leaderboard/' + pid);
    const prev = (await ref.once('value')).val() || {};
    const won = computed.winnerUid === pid && !computed.friendRoom && !computed.restart;
    const alreadyCounted = prev.lastHandId === handId;
    await ref.set({
      name: String(prev.name || (room.players && room.players[pid] && room.players[pid].name) || '플레이어').slice(0, 40),
      wallet: walletResults[pid].balance,
      wins: Math.max(0, Math.floor(Number(prev.wins) || 0)) + (won && !alreadyCounted ? 1 : 0),
      level: Math.max(1, Math.floor(Number(prev.level) || 1)),
      ts: Date.now(),
      lastHandId: handId,
    });
  }
  return result;
}

exports.settleHand = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const data = request.data || {};
  const handId = cleanHandId(data.handId);
  const meta = await loadHand(handId, uid);

  const settleRef = db.ref('settlements/' + handId);
  const prev = (await settleRef.once('value')).val();
  if (prev && prev.status === 'settled') return { ...prev.result, duplicate: true };
  if (prev && prev.status === 'applying') {
    /* 선점한 요청이 죽었으면 임대 시간이 지난 뒤 저장된 계산으로 이어서 적용한다 */
    if (Date.now() - (prev.claimedAt || 0) < APPLYING_LEASE_MS) {
      throw new HttpsError('aborted', '다른 요청이 정산 중입니다. 잠시 뒤 다시 요청하세요.');
    }
    const takeTx = await settleRef.transaction((cur) => {
      if (!cur || cur.status !== 'applying') return undefined;
      if (Date.now() - (cur.claimedAt || 0) < APPLYING_LEASE_MS) return undefined;
      return { ...cur, claimedBy: uid, claimedAt: Date.now(), recovered: true };
    });
    if (!takeTx.committed) {
      const cur = (await settleRef.once('value')).val();
      if (cur && cur.status === 'settled') return { ...cur.result, duplicate: true };
      throw new HttpsError('aborted', '다른 요청이 정산 중입니다. 잠시 뒤 다시 요청하세요.');
    }
    return applySettlement(meta, takeTx.snapshot.val().computed, handId);
  }
  assertHandOpen(meta);

  const secret = (await db.ref('serverSecrets/' + handId).once('value')).val();
  if (!secret) throw new HttpsError('failed-precondition', '판 비밀 정보가 없습니다.');
  const ledger = (await db.ref('serverBetLedger/' + handId).once('value')).val()
    || core.emptyBetLedger(meta.playerUids);
  const submitted = (await db.ref('serverClaims/' + handId).once('value')).val() || {};
  const aiClaims = {};
  for (const c of Array.isArray(data.aiPlayers) ? data.aiPlayers : []) {
    const pid = String((c && c.uid) || '');
    if (core.isAiUid(pid) && meta.playerUids.includes(pid)) aiClaims[pid] = c;
  }
  /* 방 게임이 이미 종료 단계면 미제출자는 기본 선택으로 정산해 블로킹을 막는다.
   * 진행 중이면 제출을 기다린다(선택 전략을 빼앗지 않는다). */
  const roomGame = (await db.ref('rooms/' + meta.roomCode + '/game').once('value')).val();
  const gameDone = !!(roomGame && (roomGame.phase === 'done' || roomGame.phase === 'gameover')
    && Math.floor(Number(roomGame.round) || 0) === meta.round);
  const openOrders = core.openOrderMap(meta.playerUids, meta.dealerUid);

  const players = [];
  const missing = [];
  for (const pid of meta.playerUids) {
    const cards = (secret.hands[pid] || []).map(core.cardFromId).filter(Boolean);
    const hasLedger = ((ledger.events && ledger.events[pid]) || 0) > 0;
    /* 원장 기록이 전혀 없으면 기본 판돈을 낸 것으로 보고 다이 처리한다.
     * 투입을 숨기고 공짜로 이기거나 손실을 피할 수 없다. */
    const stake = hasLedger
      ? Math.max(0, Math.floor(Number(ledger.stakes[pid]) || 0))
      : Math.min(core.ANTE, Math.max(0, Math.floor(Number(meta.stakeCaps[pid]) || 0)));
    let folded = hasLedger ? !!(ledger.folded && ledger.folded[pid]) : true;
    const claim = core.isAiUid(pid) ? aiClaims[pid] : submitted[pid];
    let chosenIds = claim && Array.isArray(claim.chosenIds) ? claim.chosenIds.map(String) : null;
    let chosenKey = claim && claim.chosenKey ? String(claim.chosenKey) : null;
    if (!folded && (!chosenIds || !chosenIds.length)) {
      if (!gameDone) { missing.push(pid); }
      else {
        const best = core.bestOption(cards);
        chosenIds = best ? best.pair.map((c) => c.id) : [];
        chosenKey = best ? best.key : null;
      }
    }
    if (folded) { chosenIds = []; chosenKey = null; }
    players.push({
      uid: pid, isAI: core.isAiUid(pid), folded, stake,
      stackCap: Math.max(0, Math.floor(Number(meta.stakeCaps[pid]) || 0)),
      chosenIds: chosenIds || [], chosenKey,
      openOrder: openOrders[pid] || 0, cards,
    });
  }
  if (missing.length) {
    throw new HttpsError('failed-precondition', '아직 전원 정산 제출이 끝나지 않았습니다: ' + missing.join(','));
  }
  /* 전원 다이로 계산이 막히지 않게, 마지막 생존자는 원장 기준으로 남긴다 */
  if (players.every((p) => p.folded)) {
    const last = players.slice().sort((a, b) => b.openOrder - a.openOrder)[0];
    last.folded = false;
    const best = core.bestOption(last.cards);
    last.chosenIds = best ? best.pair.map((c) => c.id) : [];
    last.chosenKey = best ? best.key : null;
  }

  const carryIn = Math.max(0, Math.floor(Number(meta.carryIn) || 0));
  let computed;
  try {
    computed = core.computeSettlement({
      roomKind: meta.roomKind, isPrivate: false,
      humanCount: meta.humanUids.length, matchmadeVerified: !meta.friendRoom,
      /* 판돈은 원장 투입금 합+이월분으로만 계산한다 */
      potAwarded: players.reduce((sum, p) => sum + p.stake, 0) + carryIn,
      carryIn, players,
    });
  } catch (e) {
    throw new HttpsError('invalid-argument', '정산 검증 실패: ' + e.message);
  }
  /* 친구 방 여부는 시작 시점에 서버가 확정한 값을 쓴다(정산 때 바꿀 수 없음) */
  computed.friendRoom = !!meta.friendRoom;

  /* 선점: 동시 요청 중 하나만 applying 상태로 들어간다 */
  const claimTx = await settleRef.transaction((cur) => {
    if (cur && (cur.status === 'settled' || cur.status === 'applying')) return undefined;
    return {
      status: 'applying', handId, roomCode: meta.roomCode,
      claimedBy: uid, claimedAt: Date.now(), computed,
    };
  });
  if (!claimTx.committed) {
    const cur = (await settleRef.once('value')).val();
    if (cur && cur.status === 'settled') return { ...cur.result, duplicate: true };
    throw new HttpsError('aborted', '다른 요청이 정산 중입니다. 잠시 뒤 다시 요청하세요.');
  }
  return applySettlement(meta, computed, handId);
});

exports.revealSeed = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const handId = cleanHandId((request.data || {}).handId);
  const meta = await loadHand(handId, uid);
  if (meta.status !== 'settled') {
    throw new HttpsError('failed-precondition', '정산이 끝난 판만 씨앗을 공개합니다.');
  }
  const secret = (await db.ref('serverSecrets/' + handId).once('value')).val();
  await db.ref('serverHands/' + handId).update({ revealedAt: Date.now() });
  return { handId, seed: secret.seed, seedHash: meta.seedHash, deckIds: secret.deckIds };
});

/* 계정 삭제: 최근 재인증(5분 이내)한 본인만. 서버 기록을 지우고 인증 계정까지 삭제한다. */
exports.deleteAccount = onCall(CALL_OPTS, async (request) => {
  const uid = requireAuth(request);
  const authTime = Math.floor(Number(request.auth.token && request.auth.token.auth_time) || 0) * 1000;
  if (!authTime || Date.now() - authTime > 5 * 60 * 1000) {
    throw new HttpsError('failed-precondition', '비밀번호를 다시 확인한 뒤 삭제해 주세요.');
  }
  const updates = {};
  updates['cloudSaves/' + uid] = null;
  updates['wallets/' + uid] = null;
  updates['leaderboard/' + uid] = null;
  updates['reports/' + uid] = null;
  await db.ref().update(updates);
  await admin.auth().deleteUser(uid);
  return { ok: true, deleted: true };
});
