/* Shared helpers: auth storage, fetch wrapper, nav, toasts. */
const TR = (() => {
  const TOKEN_KEY = 'tr_token';
  const USER_KEY = 'tr_user';

  function token() { return localStorage.getItem(TOKEN_KEY); }
  function user() {
    try { return JSON.parse(localStorage.getItem(USER_KEY)); } catch { return null; }
  }
  function saveAuth(res) {
    localStorage.setItem(TOKEN_KEY, res.token);
    localStorage.setItem(USER_KEY, JSON.stringify({ id: res.racerId, username: res.username, role: res.role }));
  }
  function logout() {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    location.href = 'index.html';
  }

  async function api(path, method = 'GET', body) {
    const headers = { 'Content-Type': 'application/json' };
    if (token()) headers.Authorization = 'Bearer ' + token();
    const res = await fetch(path, { method, headers, body: body !== undefined ? JSON.stringify(body) : undefined });
    if (res.status === 401 && !path.startsWith('/api/auth/')) {
      logout();
      throw new Error('Session expired');
    }
    const text = await res.text();
    const data = text ? JSON.parse(text) : null;
    if (!res.ok) throw new Error((data && data.message) || ('Request failed (' + res.status + ')'));
    return data;
  }

  function requireAuth() {
    if (!token() || !user()) { location.href = 'index.html'; return null; }
    return user();
  }

  function esc(s) {
    return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  }

  function initials(name) { return (name || '?').replace('guest_', 'g').slice(0, 2).toUpperCase(); }

  function renderNav(active) {
    const u = user();
    const el = document.getElementById('nav');
    if (!el) return;
    const links = [
      ['lobby', 'lobby.html', 'Play'],
      ['leaderboard', 'leaderboard.html', 'Leaderboard'],
    ];
    if (u && u.role !== 'GUEST') links.push(['profile', 'profile.html', 'Profile']);
    if (u && u.role === 'ADMIN') links.push(['admin', 'admin.html', 'Review']);
    el.className = 'nav';
    el.innerHTML = `
      <div class="container nav-inner">
        <a class="logo" href="lobby.html"><span class="logo-mark">T_</span>TypeRace<span class="dot">.</span></a>
        <nav class="nav-links">
          ${links.map(([k, href, label]) => `<a href="${href}" class="${k === active ? 'active' : ''}">${label}</a>`).join('')}
        </nav>
        ${u ? `<div class="nav-user">
          <span class="name">${esc(u.username)}${u.role === 'GUEST' ? ' <span class="badge">guest</span>' : ''}</span>
          <div class="avatar">${esc(initials(u.username))}</div>
          <button class="btn sm ghost" id="logoutBtn">Log out</button>
        </div>` : ''}
      </div>`;
    const lb = document.getElementById('logoutBtn');
    if (lb) lb.onclick = logout;
  }

  function toast(msg, type = '') {
    let wrap = document.querySelector('.toast-wrap');
    if (!wrap) { wrap = document.createElement('div'); wrap.className = 'toast-wrap'; document.body.appendChild(wrap); }
    const t = document.createElement('div');
    t.className = 'toast ' + type;
    t.textContent = msg;
    wrap.appendChild(t);
    setTimeout(() => t.remove(), 3500);
  }

  function param(name) { return new URLSearchParams(location.search).get(name); }

  function fmtMs(ms) {
    if (ms == null) return '—';
    const s = ms / 1000;
    return s < 60 ? s.toFixed(1) + 's' : Math.floor(s / 60) + 'm ' + Math.round(s % 60) + 's';
  }

  const MODES = ['SHORT', 'MEDIUM', 'LONG', 'QUOTE', 'CODE'];
  const MODE_LABEL = { SHORT: 'Short', MEDIUM: 'Medium', LONG: 'Long', QUOTE: 'Quotes', CODE: 'Code' };
  const REASON_LABEL = {
    BURST: 'Input burst', IMPOSSIBLE_WPM: 'Impossible WPM', TOO_PERFECT: 'Too perfect',
    SEQ_TAMPERING: 'Sequence tampering', ROBOTIC_RHYTHM: 'Robotic rhythm',
  };

  return { token, user, saveAuth, logout, api, requireAuth, esc, initials, renderNav, toast, param, fmtMs, MODES, MODE_LABEL, REASON_LABEL };
})();
