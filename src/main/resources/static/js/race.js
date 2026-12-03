/* Race page: room lobby, countdown, typing, live progress and results. */
(() => {
  const me = TR.requireAuth();
  if (!me) return;
  TR.renderNav('lobby');

  const code = (TR.param('code') || '').toUpperCase();
  const debug = TR.param('debug') === '1';
  if (!code) { location.href = 'lobby.html'; return; }

  const $ = id => document.getElementById(id);
  const BATCH_MS = 200;
  const MAX_BATCH = 40;

  const S = {
    room: null,
    phase: 'lobby',          // lobby | countdown | racing | done | spectating
    raceId: null,
    passage: '',
    typed: '',
    pending: '',
    seq: 0,
    errors: 0,
    keystrokes: 0,
    localStart: 0,
    finishedAt: 0,
    progress: {},            // racerId -> {pct, wpm, finished}
    lobbyDeadline: 0,
    raceSubs: [],
    results: null,
  };

  let client = null;

  // ------------------------------------------------------------------ boot
  init();

  async function init() {
    $('roomCode').textContent = code;
    try {
      S.room = await TR.api(`/api/rooms/${code}/join`, 'POST');
    } catch (err) {
      try {
        S.room = await TR.api(`/api/rooms/${code}`);
      } catch (e2) {
        TR.toast(err.message, 'error');
        setTimeout(() => location.href = 'lobby.html', 1500);
        return;
      }
      TR.toast(err.message, 'error');
    }
    renderRoom();
    connect();
    setInterval(tick, BATCH_MS);
    if (debug) $('debugBar').classList.remove('hidden');
  }

  function connect() {
    client = new StompJs.Client({
      webSocketFactory: () => new SockJS('/ws'),
      connectHeaders: { token: TR.token() },
      reconnectDelay: 2000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
    });
    client.onConnect = () => {
      client.subscribe(`/topic/rooms/${code}`, m => onRoomEvent(JSON.parse(m.body)));
      S.raceSubs = [];
      if (S.raceId) subscribeRace(S.raceId);
      const st = S.room && S.room.status;
      if ((st === 'COUNTDOWN' || st === 'RACING') && S.phase === 'lobby') {
        S.phase = 'spectating';
        S.raceId = S.room.currentRaceId;
        subscribeRace(S.raceId);
        $('passageHint').innerHTML = 'A race is already in progress.<br>You can watch it and join the next one.';
      }
      renderStatus();
    };
    client.onStompError = f => TR.toast('Connection error: ' + (f.headers.message || 'unknown'), 'error');
    client.onWebSocketClose = () => { if (S.phase !== 'done') setStatus('Reconnecting…', 'warn'); };
    client.activate();
  }

  function subscribeRace(raceId) {
    if (!client || !client.connected || !raceId) return;
    S.raceSubs.forEach(s => { try { s.unsubscribe(); } catch { /* ignore */ } });
    S.raceSubs = [
      client.subscribe(`/topic/races/${raceId}/progress`, m => onProgress(JSON.parse(m.body))),
      client.subscribe(`/topic/races/${raceId}/results`, m => showResults(JSON.parse(m.body))),
    ];
  }

  // ------------------------------------------------------------------ events
  function onRoomEvent(ev) {
    if (ev.room) S.room = ev.room;
    switch (ev.type) {
      case 'PLAYER_JOINED':
      case 'PLAYER_LEFT':
        break;
      case 'LOBBY_TIMER':
        S.lobbyDeadline = Date.now() + ev.countdownSec * 1000;
        break;
      case 'COUNTDOWN':
        if (ev.raceId && ev.raceId !== S.raceId) prepareRace(ev.raceId);
        if (S.phase !== 'spectating') S.phase = 'countdown';
        showCountdown(ev.countdownSec);
        break;
      case 'RACE_START':
        if (ev.raceId !== S.raceId) prepareRace(ev.raceId);
        startRace(ev.passageText);
        break;
      case 'RACE_END':
        hideCountdown();
        TR.api(`/api/races/${ev.raceId}/results`).then(showResults).catch(() => {});
        break;
    }
    renderRoom();
  }

  function prepareRace(raceId) {
    Object.assign(S, {
      raceId, passage: '', typed: '', pending: '', seq: 0, errors: 0, keystrokes: 0,
      localStart: 0, finishedAt: 0, progress: {}, results: null, lobbyDeadline: 0,
    });
    $('resultsCard').classList.add('hidden');
    $('passage').innerHTML = '';
    $('passageHint').classList.remove('hidden');
    $('passageHint').innerHTML = 'Get ready…';
    subscribeRace(raceId);
  }

  function startRace(text) {
    hideCountdown();
    const inRace = S.room.players.some(p => p.id === me.id);
    S.passage = text;
    S.localStart = Date.now();
    if (!inRace || S.phase === 'spectating') {
      S.phase = 'spectating';
      $('passageHint').innerHTML = 'Spectating — you will be in the next race.';
      renderPassage();
      return;
    }
    S.phase = 'racing';
    $('passageHint').classList.add('hidden');
    renderPassage();
    focusInput();
  }

  function onProgress(p) {
    S.progress[p.racerId] = { pct: p.progressPct, wpm: p.wpm, finished: p.finished };
    renderTrack();
  }

  // ------------------------------------------------------------------ typing
  document.addEventListener('keydown', e => {
    if (S.phase !== 'racing' || S.finishedAt) return;
    if (e.target && e.target.tagName === 'INPUT' && e.target.id !== 'hiddenInput') return;
    if (e.ctrlKey || e.metaKey || e.altKey) {
      if (['v', 'V', 'Insert'].includes(e.key)) e.preventDefault();
      return;
    }
    if (e.key === 'Backspace') {
      e.preventDefault();
      if (S.typed.length) {
        S.typed = S.typed.slice(0, -1);
        S.pending += '\b';
      }
    } else if (e.key.length === 1) {
      e.preventDefault();
      if (S.typed.length >= S.passage.length + 10) return;
      const i = S.typed.length;
      const prefixOk = S.passage.startsWith(S.typed);
      if (!(prefixOk && S.passage[i] === e.key)) S.errors++;
      S.keystrokes++;
      S.typed += e.key;
      S.pending += e.key;
    } else {
      return;
    }
    if (S.typed === S.passage) {
      S.finishedAt = Date.now();
      flush();
      TR.toast('Finished! Waiting for the others…', 'ok');
    }
    renderPassage();
    renderLive();
  });

  ['paste', 'drop', 'cut'].forEach(t => document.addEventListener(t, e => {
    if (S.phase === 'racing') { e.preventDefault(); TR.toast('Pasting is disabled', 'error'); }
  }));

  $('passageBox').addEventListener('click', focusInput);
  $('hiddenInput').addEventListener('focus', () => $('passageBox').classList.add('focused'));
  $('hiddenInput').addEventListener('blur', () => $('passageBox').classList.remove('focused'));
  function focusInput() { $('hiddenInput').focus({ preventScroll: true }); }

  function flush() {
    if (!client || !client.connected || !S.raceId) return;
    while (S.pending.length) {
      const chunk = S.pending.slice(0, MAX_BATCH);
      S.pending = S.pending.slice(MAX_BATCH);
      client.publish({
        destination: `/app/races/${S.raceId}/input`,
        body: JSON.stringify({ seq: S.seq++, text: chunk, clientTs: Date.now() }),
      });
    }
  }

  function tick() {
    if (S.phase === 'racing') { flush(); renderLive(); }
    if (S.lobbyDeadline) renderStatus();
  }

  // debug: send the rest of the passage instantly to demonstrate cheat detection
  $('cheatBtn').onclick = () => {
    if (S.phase !== 'racing' || S.finishedAt) { TR.toast('Start a race first', 'error'); return; }
    const rest = S.passage.slice(S.typed.length);
    S.typed = S.passage;
    S.keystrokes += rest.length;
    S.pending += rest.slice(0, 1);
    flush();
    S.pending += rest.slice(1);
    flush();
    S.finishedAt = Date.now();
    renderPassage(); renderLive();
    TR.toast('Burst sent — this result should be flagged', 'error');
  };

  // ------------------------------------------------------------------ render
  function correctLen() {
    let i = 0;
    while (i < S.typed.length && i < S.passage.length && S.typed[i] === S.passage[i]) i++;
    return i;
  }

  function renderPassage() {
    const p = S.passage, t = S.typed;
    if (!p) { $('passage').innerHTML = ''; return; }
    const ok = correctLen();
    let html = '';
    for (let i = 0; i < p.length; i++) {
      const ch = TR.esc(p[i]);
      let cls = '';
      if (i < ok) cls = 'c';
      else if (i < t.length) cls = 'w' + (p[i] === ' ' ? ' space' : '');
      if (i === t.length && S.phase === 'racing' && !S.finishedAt) cls += ' cur';
      html += cls ? `<span class="${cls.trim()}">${ch}</span>` : ch;
    }
    if (t.length > p.length) html += `<span class="extra">${TR.esc(t.slice(p.length))}</span>`;
    $('passage').innerHTML = html;
  }

  function myStats() {
    const ok = correctLen();
    const end = S.finishedAt || Date.now();
    const ms = S.localStart ? end - S.localStart : 0;
    const wpm = ms > 0 ? (ok / 5) / (ms / 60000) : 0;
    const acc = S.keystrokes ? Math.max(0, (S.keystrokes - S.errors) / S.keystrokes * 100) : 100;
    const pct = S.passage ? ok / S.passage.length * 100 : 0;
    return { wpm, acc, pct, ms };
  }

  function renderLive() {
    const s = myStats();
    $('liveWpm').textContent = Math.round(s.wpm);
    $('liveAcc').textContent = Math.round(s.acc) + '%';
    $('liveTime').textContent = (s.ms / 1000).toFixed(1) + 's';
    $('liveProg').textContent = Math.round(s.pct) + '%';
    S.progress[me.id] = { pct: s.pct, wpm: s.wpm, finished: !!S.finishedAt };
    renderTrack();
  }

  function renderRoom() {
    const r = S.room;
    if (!r) return;
    $('roomType').textContent = r.type === 'PRIVATE' ? 'Private room' : 'Public race';
    $('roomMode').textContent = TR.MODE_LABEL[r.mode] || r.mode;
    $('playerCount').textContent = `${r.players.length}/8`;
    $('playerList').innerHTML = r.players.map(p => `
      <li>
        <div class="avatar">${TR.esc(TR.initials(p.username))}</div>
        <span>${TR.esc(p.username)}</span>
        ${p.id === me.id ? '<span class="badge accent">you</span>' : ''}
        <div class="spacer"></div>
        ${p.id === r.hostId ? '<span title="Host">👑</span>' : ''}
      </li>`).join('') || '<li class="muted">No one here yet</li>';

    const isHost = r.hostId === me.id;
    const canStart = isHost && (r.status === 'WAITING' || (r.status === 'FINISHED' && r.type === 'PRIVATE'));
    $('startBtn').classList.toggle('hidden', !canStart || S.phase === 'racing' || S.phase === 'countdown');
    $('lobbyHint').textContent = r.type === 'PRIVATE'
      ? (isHost ? 'Share the code, then press Start race when everyone is in.' : 'Waiting for the host to start the race.')
      : 'Public races start 10 s after a second racer joins, or instantly with 8.';
    renderStatus();
    renderTrack();
  }

  function setStatus(text, cls = '') {
    const el = $('statusPill');
    el.className = 'badge status-pill ' + cls;
    el.innerHTML = text;
  }

  function renderStatus() {
    const r = S.room;
    if (!r) return;
    if (S.phase === 'racing') return setStatus('<span class="live-dot"></span> Racing', 'ok');
    if (S.phase === 'countdown') return setStatus('Starting…', 'accent');
    if (S.phase === 'done') return setStatus('Finished', '');
    if (S.phase === 'spectating') return setStatus('Spectating', 'warn');
    if (S.lobbyDeadline && r.status === 'WAITING') {
      const left = Math.max(0, Math.ceil((S.lobbyDeadline - Date.now()) / 1000));
      if (left > 0) return setStatus(`Auto-start in ${left}s`, 'accent');
      S.lobbyDeadline = 0;
    }
    if (r.status === 'FINISHED') return setStatus('Race over', '');
    setStatus(r.players.length < 2 ? 'Waiting for players' : 'Waiting to start', '');
  }

  function renderTrack() {
    const r = S.room;
    if (!r) return;
    const lanes = r.players.map(p => {
      const pr = S.progress[p.id] || { pct: 0, wpm: 0, finished: false };
      const pct = Math.min(100, pr.pct);
      const mine = p.id === me.id;
      const car = pr.finished ? '🏁' : (mine ? '🏎️' : '🚙');
      return `
        <div class="lane ${mine ? 'me' : ''} ${pr.finished ? 'done' : ''}">
          <div class="who">${TR.esc(p.username)}${mine ? '<span class="you">YOU</span>' : ''}</div>
          <div class="bar"><div class="fill" style="width:${pct}%"></div><span class="car" style="left:${Math.max(pct, 6)}%">${car}</span></div>
          <div class="wpm">${Math.round(pr.wpm)} <small>wpm</small></div>
        </div>`;
    });
    $('track').innerHTML = lanes.join('') || '<div class="empty">Waiting for racers…</div>';
  }

  function showCountdown(n) {
    $('countdown').classList.remove('hidden');
    const num = $('countdownNum');
    num.textContent = n;
    num.style.animation = 'none';
    void num.offsetWidth;
    num.style.animation = '';
  }
  function hideCountdown() { $('countdown').classList.add('hidden'); }

  function showResults(list) {
    if (!list || !list.length) return;
    S.results = list;
    if (S.phase === 'racing' && !S.finishedAt) S.finishedAt = Date.now();
    S.phase = 'done';
    $('passageHint').classList.remove('hidden');
    $('passageHint').innerHTML = 'Race finished.';
    renderPassage();
    hideCountdown();

    const medal = ['🥇', '🥈', '🥉'];
    $('resultsBody').innerHTML = list.map(r => {
      let status = r.status === 'FINISHED' ? '<span class="badge ok">Finished</span>' : '<span class="badge warn">DNF</span>';
      if (r.flagged) status = `<span class="badge bad">⚑ ${TR.esc(TR.REASON_LABEL[r.flagReason] || r.flagReason)}</span>`;
      const rk = !r.flagged && r.status === 'FINISHED' && r.rank <= 3 ? `<span class="medal">${medal[r.rank - 1]}</span>` : r.rank;
      return `<tr class="${r.racerId === me.id ? 'me' : ''}">
        <td class="rank">${rk}</td>
        <td><b>${TR.esc(r.username)}</b></td>
        <td class="num">${r.wpm.toFixed(1)}</td>
        <td class="num">${r.accuracy.toFixed(1)}%</td>
        <td class="num">${TR.fmtMs(r.finishMs)}</td>
        <td>${status}</td></tr>`;
    }).join('');

    const mine = list.find(r => r.racerId === me.id);
    if (mine) {
      $('myResultWpm').textContent = mine.flagged ? 'Flagged' : (mine.status === 'DNF' ? 'DNF' : mine.wpm.toFixed(1));
      $('myResultLbl').textContent = mine.flagged
        ? 'This result was sent for admin review'
        : mine.status === 'DNF' ? 'did not finish' : `wpm · ${mine.accuracy.toFixed(1)}% accuracy · place #${mine.rank}`;
    } else {
      $('myResultWpm').textContent = '🏁';
      $('myResultLbl').textContent = 'Race results';
    }
    $('resultsCard').classList.remove('hidden');
    $('resultsCard').scrollIntoView({ behavior: 'smooth', block: 'start' });
    renderRoom();
  }

  // ------------------------------------------------------------------ buttons
  $('startBtn').onclick = async () => {
    try { S.room = await TR.api(`/api/rooms/${code}/start`, 'POST'); renderRoom(); }
    catch (err) { TR.toast(err.message, 'error'); }
  };

  $('leaveBtn').onclick = async () => {
    try { await TR.api(`/api/rooms/${code}/leave`, 'POST'); } catch { /* ignore */ }
    if (client) client.deactivate();
    location.href = 'lobby.html';
  };

  $('againBtn').onclick = async () => {
    if (S.room.type === 'PUBLIC') {
      try {
        const room = await TR.api('/api/matchmaking/join?mode=' + S.room.mode, 'POST');
        if (client) client.deactivate();
        location.href = 'race.html?code=' + room.code + (debug ? '&debug=1' : '');
      } catch (err) { TR.toast(err.message, 'error'); }
      return;
    }
    S.phase = 'lobby';
    $('resultsCard').classList.add('hidden');
    $('passage').innerHTML = '';
    $('passageHint').classList.remove('hidden');
    $('passageHint').innerHTML = S.room.hostId === me.id ? 'Press <b>Start race</b> when everyone is ready.' : 'Waiting for the host to start the next race…';
    S.progress = {};
    renderRoom();
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  $('copyBtn').onclick = async () => {
    const link = `${location.origin}/race.html?code=${code}`;
    try { await navigator.clipboard.writeText(link); TR.toast('Invite link copied', 'ok'); }
    catch { TR.toast(link); }
  };
})();
