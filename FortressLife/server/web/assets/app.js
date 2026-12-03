/*
 * 筑基人生 · 森林前端
 * 零依赖 ES module。数据全部来自 FortressLife 后端：
 *   /game/state  → 六棵树（grove.trees）+ 分区 + 任务 + 钱包
 *   /suggestions → 个性化建议
 *   /game/ledger → 石头/侵蚀审计
 * 设计原则跟随 App：温柔陪伴、不惩罚、无排行榜。
 */

/* ---------------- 静态配置 ---------------- */
const ZONES = [
  { id: 'sleep',     name: '睡眠中枢', short: '睡眠', color: '#7d9bd1', hint: '23:30 前关灯，睡够固定时长' },
  { id: 'strength',  name: '肌力库房', short: '力量', color: '#c98a6a', hint: '每天 10 分钟身体活动' },
  { id: 'nutrition', name: '营养食堂', short: '营养', color: '#8fbf6a', hint: '三餐都有蛋白质' },
  { id: 'surface',   name: '体表防线', short: '皮肤', color: '#d9b06a', hint: '早晚清洁，白天防晒' },
  { id: 'mind',      name: '精神中枢', short: '心理', color: '#a58bc9', hint: '5 分钟离线放空' },
  { id: 'posture',   name: '体态骨架', short: '体态', color: '#7fc1b8', hint: '每小时起身 2 分钟' },
];
const ZONE_MAP = Object.fromEntries(ZONES.map(z => [z.id, z]));

const STAGE_LABEL = { seedling: '幼苗', sapling: '小树', growing: '生长中', flourishing: '繁茂', withered: '需照顾' };
const STAGE_DESC = {
  seedling: '刚种下，慢慢来', sapling: '正在扎根', growing: '长势不错', flourishing: '枝繁叶茂', withered: '有点干了，浇点水',
};
const STATUS_LABEL = { GREEN: '绿灯', YELLOW: '黄灯', RED: '红灯' };
const NOTIF_TYPES = [
  ['reminder', '每日提醒'],
  ['red_zone', '分区需要照顾'],
  ['level_up', '关卡通过'],
  ['comeback', '回来看看'],
];

/* ---------------- 全局状态 ---------------- */
const State = {
  access: null, refresh: null, user: null,
  base: null, game: null, suggestions: null, ledger: null,
  notif: null, status: null, contentVersion: null,
  view: 'forest', refreshing: false, feedback: {},
};

/* ---------------- 基础工具 ---------------- */
const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => [...root.querySelectorAll(sel)];

function esc(s) {
  return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
function stoneSVG(size = 13) {
  return `<svg class="ic-stone" width="${size}" height="${size}" viewBox="0 0 24 24" aria-hidden="true"><ellipse cx="12" cy="11.5" rx="8" ry="6.2" fill="currentColor" opacity=".9"/><ellipse cx="9" cy="9.2" rx="3.1" ry="2" fill="#fff" opacity=".35"/></svg>`;
}
function fmtDate(iso) {
  if (!iso) return '—';
  const s = String(iso);
  // 服务器逻辑日期 YYYY-MM-DD：只做字符串格式化，不经过 new Date，避免浏览器时区漂移。
  if (/^\d{4}-\d{2}-\d{2}$/.test(s)) {
    const [y, m, d] = s.split('-');
    return `${y}/${m}/${d}`;
  }
  // created_at 是 ISO-8601 UTC：用 UTC getter 取值，与服务端口径一致。
  const d = new Date(s);
  if (Number.isNaN(d.getTime())) return s;
  return `${d.getUTCFullYear()}/${String(d.getUTCMonth() + 1).padStart(2, '0')}/${String(d.getUTCDate()).padStart(2, '0')}`;
}
function apiBase() {
  if (State.base) return State.base;
  const stored = localStorage.getItem('fl_api_base');
  if (stored) return stored.replace(/\/+$/, '');
  // 本地开发：静态服务在 8090/5500/3000 等端口时，API 默认在 8000
  const devPorts = ['3000', '5173', '5500', '8090', '8080', '8081'];
  if (location.protocol.startsWith('http') && devPorts.includes(location.port)) {
    return `${location.protocol}//${location.hostname}:8000`;
  }
  return '/api';
}

let toastTimer = null;
function toast(msg, isErr = false) {
  const el = $('#toast');
  el.textContent = msg;
  el.classList.toggle('err', isErr);
  el.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove('show'), 2800);
}
function loading(on) { $('#loading').hidden = !on; }

/* ---------------- API 客户端 ---------------- */
const FRIENDLY_409 = {
  stale_version: '存档已在别处更新，已为你刷新',
  tasks_locked: '先读完就医提示，任务才会解锁',
  level_locked: '这一关还没解锁',
  duplicate: '今天已经记过这一项',
  // 后端 game_engine.complete_task 实际抛出的码（game_engine.py:544）。
  already_completed: '今天已经结算过了',
  // 注意：后端没有 version_ahead 码。sync.py:104 与 routers/game.py:75 对
  // 版本落后与超前统一返回 stale_version，上面已有对应陈述句，不新增猜测键名。
};
class ApiError extends Error {
  constructor(status, detail) {
    const d = detail && typeof detail === 'object' ? detail : null;
    const code = (d && d.error) || '';
    const raw = (d && d.message) || (typeof detail === 'string' ? detail : '');
    super(raw || code || `HTTP ${status}`);
    this.status = status;
    this.detail = detail;
    this.errorCode = code;
    // 保留原始 message（this.message）；friendlyMessage 只做陈述事实的中文提示。
    this.friendlyMessage = FRIENDLY_409[code] || raw || `HTTP ${status}`;
  }
}
let refreshPromise = null;

async function refreshTokens() {
  if (!State.refresh) throw new ApiError(401, '未登录');
  if (!refreshPromise) {
    refreshPromise = fetch(apiBase() + '/auth/refresh', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refresh_token: State.refresh }),
    }).then(async r => {
      if (!r.ok) throw new ApiError(r.status, await safeDetail(r));
      const t = await r.json();
      setTokens(t);
      return t;
    }).finally(() => { refreshPromise = null; });
  }
  return refreshPromise;
}

async function safeDetail(r) {
  try { const j = await r.json(); return j.detail ?? j; } catch { return `HTTP ${r.status}`; }
}

async function api(path, opts = {}, retried = false) {
  const method = String(opts.method || 'GET').toUpperCase();
  const hasBody = opts.body != null && method !== 'GET' && method !== 'HEAD';
  const headers = {
    ...(hasBody && !(opts.body instanceof FormData) ? { 'Content-Type': 'application/json' } : {}),
    ...(opts.headers || {}),
  };
  if (State.access) headers.Authorization = 'Bearer ' + State.access;
  let res;
  try {
    res = await fetch(apiBase() + path, { ...opts, headers });
  } catch (e) {
    throw new ApiError(0, '网络连接失败，检查服务器地址或网络');
  }
  if (res.status === 401 && !retried && State.refresh) {
    try { await refreshTokens(); } catch { logout(); throw new ApiError(401, '登录已过期'); }
    return api(path, opts, true);
  }
  if (!res.ok) throw new ApiError(res.status, await safeDetail(res));
  if (res.status === 204) return null;
  return res.json();
}

let signedOut = false;
function setTokens(t) {
  signedOut = false;
  State.access = t.access_token; State.refresh = t.refresh_token;
  localStorage.setItem('fl_access', State.access);
  localStorage.setItem('fl_refresh', State.refresh);
}
function clearTokens() {
  State.access = State.refresh = null;
  localStorage.removeItem('fl_access'); localStorage.removeItem('fl_refresh');
}

/* ---------------- 启动 ---------------- */
boot();

async function boot() {
  bindStaticEvents();
  State.access = localStorage.getItem('fl_access');
  State.refresh = localStorage.getItem('fl_refresh');
  State.base = localStorage.getItem('fl_api_base') || null;
  if (!State.access) { showAuth(); return; }
  loading(true);
  try {
    await loadAll();
    const box = $('#boot-error');
    if (box) box.hidden = true;
  } catch (e) {
    if (e.status === 401) {
      clearTokens();
      showAuth();
    } else {
      // 加载失败不是鉴权失效：保留已保存的令牌，停留主应用并显示可重试失败态。
      $('#auth-screen').hidden = true;
      $('#app').hidden = false;
      const box = $('#boot-error');
      if (box) {
        box.hidden = false;
        const msg = $('#boot-error-message');
        if (msg) msg.textContent = e.friendlyMessage || e.message || '加载失败，请稍后重试。';
      }
    }
  } finally { loading(false); }
}

async function loadAll() {
  State.user = await api('/auth/me');
  State.status = await api('/sync/status');
  State.contentVersion = await api('/content/version').catch(() => null);
  State.notif = await api('/notifications/settings').catch(() => null);

  if (!State.status.has_save) {
    enterApp();
    showView('onboarding');
    return;
  }
  State.game = await api('/game/state');
  State.suggestions = await api('/suggestions').catch(e => e.status === 404 ? null : Promise.reject(e));
  State.ledger = await api('/game/ledger?limit=50').catch(() => null);
  enterApp();
  renderAll();
}

function showAuth() {
  $('#auth-screen').hidden = false;
  $('#app').hidden = true;
}
function enterApp() {
  $('#auth-screen').hidden = true;
  $('#app').hidden = false;
  $('#settings-email').textContent = State.user ? `${State.user.email}${State.user.nickname ? ' · ' + State.user.nickname : ''}` : '—';
  $('#settings-content').textContent = State.contentVersion?.version ? `内容版本 v${State.contentVersion.version} · ${State.contentVersion.counts?.tasks ?? '—'} 个任务` : '';
  $('#api-base-input').value = localStorage.getItem('fl_api_base') || '';
}

/* ---------------- 视图切换 ---------------- */
function showView(name) {
  State.view = name;
  $$('.view').forEach(v => { v.hidden = v.id !== 'view-' + name; });
  $$('.tab').forEach(t => {
    const on = t.dataset.view === name;
    t.classList.toggle('is-on', on);
    if (on) t.setAttribute('aria-current', 'page'); else t.removeAttribute('aria-current');
  });
  window.scrollTo({ top: 0, behavior: 'smooth' });
  if (name === 'settings') renderNotifSettings();
}
function switchView(name) {
  showView(name);
  if (name === 'advice' && !State.suggestions) loadSuggestions();
  if (name === 'ledger' && !State.ledger) loadLedger();
}

/* ---------------- 渲染 ---------------- */
function renderAll() {
  if (!State.game) return;
  const g = State.game;
  const sum = g.grove?.summary || {};
  $('#stat-health').textContent = sum.average_health != null ? sum.average_health : '—';
  $('#stat-stones').textContent = g.wallet?.stones ?? '—';

  renderGreeting();
  renderScene(g);
  renderZoneGrid(g);
  renderTodayTasks(g);
  renderTasks(g);
  renderAdvice();
  renderLedger();
  const basics = (g.tasks_today || []).filter(t => t.tier === 'BASELINE');
  const undone = basics.filter(t => !t.done_today && !t.locked).length;
  $('#badge-tasks').textContent = undone;
  $('#badge-tasks').hidden = undone === 0;
}

function renderGreeting() {
  const h = new Date().getHours();
  const word = h < 6 ? '夜深了' : h < 11 ? '早上好' : h < 14 ? '中午好' : h < 18 ? '下午好' : '晚上好';
  const name = State.user?.nickname || '你';
  $('#greeting-title').textContent = `${word}，${name}`;
  const g = State.game;
  const date = g?.server_logical_date ? fmtDate(g.server_logical_date) : '';
  $('#greeting-sub').textContent = date ? `今天是 ${date} · 看看你的森林` : '看看你的森林';
}

function treeSVG(stage, health, uid) {
  const hp = Math.max(0, Math.min(100, health)) / 100;
  const gid = 'grad-' + uid;
  if (stage === 'withered') {
    return `<svg class="tree-art" viewBox="0 0 100 140" role="img" aria-hidden="true">
      <ellipse cx="50" cy="131" rx="26" ry="6" fill="rgba(60,50,35,.15)"/>
      <path d="M50 130V70" stroke="#8a6f52" stroke-width="6" stroke-linecap="round"/>
      <path d="M50 96 L34 78 M50 88 L64 72 M50 108 L40 96" stroke="#8a6f52" stroke-width="3.5" stroke-linecap="round" fill="none"/>
      <path d="M34 78 q-6 -6 -2 -12" stroke="#a08b6f" stroke-width="2" fill="none" stroke-linecap="round"/>
      <circle cx="30" cy="112" r="3" fill="#c9a86a" opacity=".7"/>
      <circle cx="66" cy="118" r="2.5" fill="#c9a86a" opacity=".6"/>
      <circle cx="58" cy="126" r="2" fill="#c9a86a" opacity=".5"/>
    </svg>`;
  }
  const scale = stage === 'seedling' ? 0.42 : stage === 'sapling' ? 0.66 : stage === 'growing' ? 0.84 : 1;
  const trunkH = 62 * scale;
  const trunkY = 130 - trunkH;
  const canopy = {
    seedling: { r: 15, cy: 108, spread: 10, n: 3 },
    sapling: { r: 20, cy: 92, spread: 16, n: 5 },
    growing: { r: 24, cy: 80, spread: 22, n: 6 },
    flourishing: { r: 27, cy: 70, spread: 26, n: 8 },
  }[stage];
  const c1 = '#2f9e6e', c2 = '#38ab79', c3 = '#4cbb8a';
  const blobs = [];
  const offsets = [
    [0, 0, 1.0], [-1, 0.35, 0.8], [1, 0.35, 0.8], [-0.65, -0.5, 0.78],
    [0.65, -0.5, 0.78], [0, -0.95, 0.66], [-0.4, 0.9, 0.6], [0.4, 0.9, 0.6],
  ];
  for (let i = 0; i < canopy.n; i++) {
    const [dx, dy, s] = offsets[i];
    const cx = 50 + dx * canopy.spread;
    const cy = canopy.cy + dy * canopy.r;
    const r = canopy.r * s;
    const fill = i % 3 === 0 ? c1 : i % 3 === 1 ? c2 : c3;
    blobs.push(`<circle cx="${cx.toFixed(1)}" cy="${cy.toFixed(1)}" r="${r.toFixed(1)}" fill="${fill}" opacity="${(0.72 + hp * 0.26).toFixed(2)}"/>`);
  }
  const blossoms = stage === 'flourishing'
    ? [[36, 60], [64, 54], [52, 44], [44, 72]].map(([x, y]) => `<circle cx="${x}" cy="${y}" r="2.4" fill="#ffe9a8"/>`).join('')
    : stage === 'growing' ? `<circle cx="58" cy="62" r="2" fill="#ffe9a8"/>` : '';
  const lean = stage === 'seedling' ? '' : '';
  return `<svg class="tree-art" viewBox="0 0 100 140" role="img" aria-hidden="true">
    <defs>
      <linearGradient id="${gid}" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" stop-color="#9b7653"/><stop offset="1" stop-color="#7a5a3a"/>
      </linearGradient>
    </defs>
    <ellipse cx="50" cy="131" rx="${20 + 8 * scale}" ry="5.5" fill="rgba(40,60,45,.16)"/>
    <rect x="${50 - 3.5 * scale}" y="${trunkY}" width="${7 * scale}" height="${trunkH}" rx="${3 * scale}" fill="url(#${gid})" ${lean}/>
    ${blobs.join('')}
    ${blossoms}
  </svg>`;
}

function renderScene(g) {
  const trees = g.grove?.trees || [];
  $('#grove').innerHTML = trees.map((t, i) => {
    const z = ZONE_MAP[t.zone] || { name: t.zone, short: t.zone };
    return `<button class="tree tree-${t.stage}" data-zone="${esc(t.zone)}" aria-label="${esc(z.name)}，${STAGE_LABEL[t.stage] || t.stage}，健康 ${t.health}">
      ${treeSVG(t.stage, t.health, 't' + i)}
      <span class="tree-label">${esc(z.short)} ${t.health}</span>
    </button>`;
  }).join('');
  const s = g.grove?.summary || {};
  if (!trees.length) $('#grove').innerHTML = '<p class="muted">森林数据还没有加载出来。刷新后再试。</p>';
  $('#scene-caption').textContent = trees.length
    ? `平均健康 ${s.average_health ?? '—'} · ${s.flourishing || 0} 棵繁茂 · ${s.withered || 0} 棵需照顾`
    : '';
}

/** 解析 "tasks_locked: <reason>" 前缀，优先用 /game/state 的逻辑原因。 */
function lockReasonText(t) {
  const raw = String(t.lock_reason || '');
  if (raw.startsWith('tasks_locked: ')) return raw.slice('tasks_locked: '.length) || '任务锁定';
  if (raw === 'level_locked') return '关卡未解锁';
  const stateReason = State.game && State.game.tasks_lock_reason;
  if (State.game && State.game.tasks_locked && stateReason) return String(stateReason);
  return '暂不可打卡';
}

function stateClass(st) { return 'state-' + (st || 'GREEN'); }
function barClass(erosion) { return erosion >= 80 ? 'bad' : erosion >= 40 ? 'warn' : ''; }

function renderZoneGrid(g) {
  const treeList = g.grove && Array.isArray(g.grove.trees) ? g.grove.trees : [];
  const zoneList = Array.isArray(g.zones) ? g.zones : [];
  if (treeList.length === 0 || zoneList.length === 0) {
    $('#zone-grid').innerHTML = '<p class="muted">分区数据还没有加载出来。刷新后再试。</p>';
    return;
  }
  const trees = Object.fromEntries(treeList.map(t => [t.zone, t]));
  const zones = Object.fromEntries(zoneList.map(z => [z.zone, z]));
  $('#zone-grid').innerHTML = ZONES.map(z => {
    const t = trees[z.id];
    const zs = zones[z.id];
    if (!t || !zs) {
      return '<div class="zone-card" aria-disabled="true"><div class="zone-card-top">'
        + `<span class="zone-name">${esc(z.name)}</span></div>`
        + '<p class="muted small">这个分区的数据还没有加载出来。</p></div>';
    }
    return `<button class="zone-card" data-zone="${z.id}" style="--zc:${z.color}">
      <div class="zone-card-top">
        <span class="zone-name"><i class="zone-dot" style="background:${z.color};display:inline-block;margin-right:6px;vertical-align:middle"></i>${z.name}</span>
        <span class="zone-state ${stateClass(zs.state)}">${STATUS_LABEL[zs.state] || '绿灯'}</span>
      </div>
      <div class="bar ${barClass(t.erosion)}"><i style="width:${Math.max(0, Math.min(100, t.health))}%"></i></div>
      <div class="zone-meta"><span>${STAGE_LABEL[t.stage] || ''} · 连续 ${t.streak_days || 0} 天</span><span>健康 ${t.health}</span></div>
    </button>`;
  }).join('');
}

function taskRow(t, compact = false) {
  const z = ZONE_MAP[t.zone] || { name: t.zone };
  const done = t.done_today;
  const effect = t.effect_if_done != null ? t.effect_if_done : Math.trunc((t.erosion_milli || 0) / 1000);
  const lockText = String(t.lock_reason || '');
  const tasksLocked = lockText.startsWith('tasks_locked: ');
  // 红灯期 effect_if_done = 0：陈述事实，不显示误导性的「侵蚀 0」。
  const effectText = effect === 0 && tasksLocked
    ? '这棵树现在需要照顾，打卡不会降低侵蚀'
    : (effect < 0 ? `侵蚀 ${effect}` : effect > 0 ? `侵蚀 +${effect}` : '侵蚀 0');
  return `<div class="task-item ${done ? 'done' : ''}">
    ${done ? `<span class="done-check"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 12l5 5 9-11" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"/></svg></span>` : ''}
    <div class="t-main">
      <div class="t-title">${esc(t.title)}</div>
      <div class="t-meta">
        <span>${esc(z.name)}</span>
        <span class="badge ${t.tier === 'ADVANCED' ? 'adv' : ''}">${t.tier === 'ADVANCED' ? '进阶' : '基石'}</span>
        <span>${effectText}</span>
        <span>${stoneSVG(13)} ${t.stones ?? 0}</span>
        ${t.locked && !done ? `<span class="muted">· ${lockReasonText(t)}</span>` : ''}
      </div>
    </div>
    ${done ? '' : `<button class="task-btn" data-task="${esc(t.id)}" ${t.locked ? 'disabled' : ''}>完成</button>`}
  </div>`;
}

function renderTodayTasks(g) {
  const basics = (g.tasks_today || []).filter(t => t.tier === 'BASELINE');
  const list = basics.filter(t => !t.done_today);
  const done = basics.filter(t => t.done_today).length;
  const total = basics.length;
  $('#today-progress').textContent = `${done} / ${total} 已完成`;
  const box = $('#today-tasks');
  if (!list.length) {
    box.innerHTML = '<div class="task-item"><div class="t-main"><div class="t-title">今天没有待办的基础任务</div><div class="t-meta"><span>去森林里坐一会儿吧</span></div></div></div>';
    return;
  }
  box.innerHTML = list.slice(0, 5).map(t => taskRow(t, true)).join('');
}

function renderTasks(g) {
  const banner = $('#tasks-lock-banner');
  if (g.tasks_locked) {
    banner.hidden = false;
    const reason = g.tasks_lock_reason || (State.game && State.game.tasks_lock_reason);
    banner.textContent = reason
      ? `任务暂时锁定：${reason}。打卡不是解除红灯的方式。`
      : '有分区处于红灯：先读完就医提示、给树浇水，任务才会解锁。打卡不是解除红灯的方式。';
  } else banner.hidden = true;
  $('#tasks-date').textContent = g.server_logical_date ? `服务器逻辑日期 ${fmtDate(g.server_logical_date)} · 每天 04:00 UTC 结算` : '';
  const byZone = {};
  for (const t of g.tasks_today || []) (byZone[t.zone] ||= []).push(t);
  const html = ZONES.filter(z => byZone[z.id]?.length).map(z => `
    <section class="zone-section">
      <h3><i class="zone-dot" style="background:${z.color}"></i>${z.name}<span class="muted small" style="font-weight:400">${z.hint}</span></h3>
      <div class="task-list">${byZone[z.id].map(t => taskRow(t)).join('')}</div>
    </section>`).join('');
  $('#tasks-container').innerHTML = html || '<p class="muted">今天没有可用任务。</p>';
}

function confidenceLabel(c) { return { high: '高', medium: '中', low: '低' }[c] || c; }

function renderAdvice() {
  const s = State.suggestions;
  const box = $('#advice-list');
  if (!s) { box.innerHTML = '<p class="muted">还没有建议。同步几天记录后，这里会基于你自己的数据给出建议。</p>'; $('#advice-meta').textContent = ''; return; }
  $('#advice-meta').textContent = s.personalised
    ? `基于你最近 ${s.history_days} 天的记录 · 窗口 ${s.window_days} 天`
    : `历史只有 ${s.history_days} 天，先给出通用建议；有 7 天记录后会变成你自己的基线。`;
  const list = s.suggestions || [];
  if (!list.length) { box.innerHTML = '<p class="muted">暂时没有需要调整的地方，保持现在就好。</p>'; return; }
  box.innerHTML = list.map(sg => {
    const z = ZONE_MAP[sg.zone] || { name: sg.zone, color: '#999' };
    const fb = State.feedback[sg.id];
    return `<article class="advice-card">
      <div class="advice-top">
        <div>
          <div class="advice-headline">${esc(sg.headline)}</div>
          <div class="small muted" style="margin-top:3px"><i class="zone-dot" style="background:${z.color};display:inline-block;margin-right:5px"></i>${esc(z.name || sg.zone)}</div>
        </div>
        <span class="conf conf-${esc(sg.confidence)}">可信度 ${confidenceLabel(sg.confidence)}</span>
      </div>
      <p class="advice-reason">${esc(sg.reason)}</p>
      <div class="advice-action">${esc(sg.action)}</div>
      <div class="advice-foot">
        <span class="source-note">${sg.source === 'personal_baseline' ? '来自你自己的记录' : '通用建议（历史不足）'}</span>
        <span>
          <button class="mini-btn ${fb === 'acted' ? 'on' : ''}" data-fb="acted" data-sid="${esc(sg.id)}" data-zone="${esc(sg.zone)}">采纳</button>
          <button class="mini-btn ${fb === 'dismissed' ? 'on' : ''}" data-fb="dismissed" data-sid="${esc(sg.id)}" data-zone="${esc(sg.zone)}">先不用</button>
        </span>
      </div>
    </article>`;
  }).join('');
}

async function loadSuggestions() {
  try { State.suggestions = await api('/suggestions'); }
  catch (e) { if (e.status === 404) State.suggestions = null; else toast(e.message, true); }
  renderAdvice();
}

function ledgerIcon(type) {
  const icons = {
    task_complete: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 20c0-8 5-13 14-14-1 9-6 14-14 14z" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"/><path d="M5 20c3-5 6-8 11-10" stroke="currentColor" stroke-width="1.6" stroke-linecap="round"/></svg>',
    event_resolve: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="4" fill="currentColor"/><path d="M12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22M4.9 4.9l1.8 1.8M17.3 17.3l1.8 1.8M19.1 4.9l-1.8 1.8M6.7 17.3l-1.8 1.8" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>',
    daily_settle: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 14.5A8.5 8.5 0 0 1 9.5 4a7 7 0 1 0 10.5 10.5z" fill="currentColor"/></svg>',
  };
  return icons[type] || '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="3" fill="currentColor"/></svg>';
}
function ledgerLabel(type) {
  return { task_complete: '完成任务', event_resolve: '情景选择', daily_settle: '每日结算' }[type] || type;
}

function renderLedger() {
  const l = State.ledger;
  const box = $('#ledger-list');
  if (!l || !l.events?.length) {
    box.innerHTML = '<p class="muted">还没有记录。完成第一个任务后，这里会出现你的第一行。仅显示最近 50 条。</p>';
    return;
  }
  box.innerHTML = l.events.map(ev => {
    const d = ev.stones_delta || 0;
    const dtxt = d === 0 ? '—' : (d > 0 ? '+' + d : String(d));
    const cls = d > 0 ? 'plus' : d < 0 ? 'minus' : '';
    return `<div class="ledger-item">
      <div class="ledger-icon">${ledgerIcon(ev.type)}</div>
      <div>
        <div class="ledger-title">${ledgerLabel(ev.type)}</div>
        <div class="ledger-sub">${fmtDate(ev.logical_date || ev.created_at)}</div>
      </div>
      <div class="ledger-delta ${cls}">${dtxt === '—' ? '' : stoneSVG(14) + ' ' + dtxt}</div>
    </div>`;
  }).join('');
}

async function loadLedger() {
  try { State.ledger = await api('/game/ledger?limit=50'); } catch (e) { toast(e.message, true); }
  renderLedger();
}

/* ---------------- 通知设置 ---------------- */
function renderNotifSettings() {
  const box = $('#notif-settings');
  const n = State.notif || { enabled: true, disabled_types: [] };
  const disabled = new Set(n.disabled_types || []);
  box.innerHTML = `
    <div class="switch-row">
      <div><div>启用通知</div><div class="small muted">总开关。关掉后所有提醒静默。</div></div>
      <label class="switch"><input type="checkbox" data-notif="enabled" ${n.enabled ? 'checked' : ''}><span class="track"></span></label>
    </div>
    ${NOTIF_TYPES.map(([k, label]) => `
      <div class="switch-row">
        <div>${label}</div>
        <label class="switch"><input type="checkbox" data-notif-type="${k}" ${disabled.has(k) ? '' : 'checked'} ${n.enabled ? '' : 'disabled'}><span class="track"></span></label>
      </div>`).join('')}`;
}

async function saveNotif(patch) {
  try {
    State.notif = await api('/notifications/settings', { method: 'PATCH', body: JSON.stringify(patch) });
    renderNotifSettings();
    toast('已更新通知设置');
  } catch (e) { toast(e.message, true); }
}

/* ---------------- 交互绑定 ---------------- */
function bindStaticEvents() {
  // 登录 tab
  $$('[data-auth-tab]').forEach(btn => btn.addEventListener('click', () => {
    $$('[data-auth-tab]').forEach(b => { b.classList.toggle('is-on', b === btn); b.setAttribute('aria-selected', b === btn); });
    const reg = btn.dataset.authTab === 'register';
    $('#nickname-field').hidden = !reg;
    $('#auth-submit').textContent = reg ? '种下第一棵树' : '进入森林';
    $('#auth-password').autocomplete = reg ? 'new-password' : 'current-password';
    $('#auth-error').textContent = '';
  }));

  $('#auth-form').addEventListener('submit', onAuthSubmit);

  // 主导航
  $$('.tab').forEach(t => t.addEventListener('click', () => switchView(t.dataset.view)));
  $('#btn-goto-tasks').addEventListener('click', () => switchView('tasks'));
  $('#btn-goto-advice').addEventListener('click', () => switchView('advice'));

  $('#btn-refresh').addEventListener('click', () => doRefresh(true));
  $('#btn-settle').addEventListener('click', onSettle);
  const retry = $('#boot-error-retry');
  if (retry) retry.addEventListener('click', async () => {
    const box = $('#boot-error');
    if (box) box.hidden = true;
    loading(true);
    try {
      await loadAll();
    } catch (e) {
      if (e.status === 401) { clearTokens(); showAuth(); }
      else {
        if (box) box.hidden = false;
        const msg = $('#boot-error-message');
        if (msg) msg.textContent = e.friendlyMessage || e.message || '加载失败，请稍后重试。';
      }
    } finally { loading(false); }
  });

  // 事件委托：完成任务 / 打开树 / 建议反馈 / 通知开关
  document.addEventListener('click', async (e) => {
    const taskBtn = e.target.closest('[data-task]');
    if (taskBtn) { await completeTask(taskBtn.dataset.task, taskBtn); return; }
    const zoneEl = e.target.closest('[data-zone]');
    if (zoneEl && !e.target.closest('[data-fb]')) { openTree(zoneEl.dataset.zone); return; }
    const fbBtn = e.target.closest('[data-fb]');
    if (fbBtn) { await sendFeedback(fbBtn); return; }
  });

  // 设置：通知开关
  $('#notif-settings').addEventListener('change', (e) => {
    const t = e.target;
    if (t.dataset.notif === 'enabled') saveNotif({ enabled: t.checked });
    else if (t.dataset.notifType) {
      const set = new Set(State.notif?.disabled_types || []);
      if (t.checked) set.delete(t.dataset.notifType); else set.add(t.dataset.notifType);
      saveNotif({ disabled_types: [...set] });
    }
  });

  // 设置：数据
  $('#btn-export-save').addEventListener('click', exportSave);
  $('#btn-export-backup').addEventListener('click', exportBackup);
  $('#btn-import-save').addEventListener('click', () => $('#import-file').click());
  $('#import-file').addEventListener('change', onImportFile);
  $('#btn-onboarding-import').addEventListener('click', () => $('#import-file').click());

  $('#btn-save-api').addEventListener('click', () => {
    const v = $('#api-base-input').value.trim().replace(/\/+$/, '');
    if (v) localStorage.setItem('fl_api_base', v); else localStorage.removeItem('fl_api_base');
    State.base = v || null;
    toast('已保存，正在重新连接…');
    setTimeout(() => location.reload(), 600);
  });
  $('#btn-logout').addEventListener('click', () => logout(true));
  $('#btn-delete').addEventListener('click', onDeleteAccount);
}

async function onAuthSubmit(e) {
  e.preventDefault();
  const isReg = $('[data-auth-tab].is-on')?.dataset.authTab === 'register';
  const email = $('#auth-email').value.trim();
  const password = $('#auth-password').value;
  const nickname = $('#auth-nickname').value.trim();
  const err = $('#auth-error');
  err.textContent = '';
  if (!email || !email.includes('@')) { err.textContent = '请输入有效邮箱'; return; }
  if (password.length < 8) { err.textContent = '密码至少 8 位'; return; }
  const btn = $('#auth-submit');
  btn.disabled = true; btn.textContent = '种树中…';
  try {
    const path = isReg ? '/auth/register' : '/auth/login';
    const body = isReg ? { email, password, ...(nickname ? { nickname } : {}) } : { email, password };
    const t = await api(path, { method: 'POST', body: JSON.stringify(body) });
    setTokens(t);
    loading(true);
    await loadAll();
    toast(isReg ? '欢迎，第一颗种子已经种下' : '欢迎回来');
  } catch (e2) {
    err.textContent = typeof e2.detail === 'string' ? e2.detail : (e2.status === 409 ? '这个邮箱已经注册过了' : e2.message || '登录失败');
  } finally {
    btn.disabled = false;
    btn.textContent = isReg ? '种下第一棵树' : '进入森林';
    loading(false);
  }
}

async function doRefresh(showToast) {
  if (State.refreshing) return;
  State.refreshing = true;
  $('#btn-refresh').classList.add('spin');
  try {
    if (!State.status?.has_save) { await loadAll(); return; }
    State.game = await api('/game/state');
    State.ledger = await api('/game/ledger?limit=50').catch(() => State.ledger);
    await loadSuggestions();
    renderAll();
    renderNotifSettings();
    if (showToast) toast('已刷新');
  } catch (e) {
    if (e.status === 404) { await loadAll(); }
    else toast(e.message || '刷新失败', true);
  } finally {
    State.refreshing = false;
    $('#btn-refresh').classList.remove('spin');
  }
}

async function completeTask(taskId, btn) {
  if (!State.game) return;
  const old = btn.textContent;
  btn.disabled = true; btn.textContent = '…';
  try {
    const r = await api('/game/task/complete', { method: 'POST', body: JSON.stringify({ task_id: taskId, base_version: State.game.version, device_id: 'web' }) });
    const d = r.erosion || {};
    toast(d.delta != null ? `完成 · 侵蚀 ${d.delta} · 石头 +${r.stones_awarded ?? 0}` : `完成 · 石头 +${r.stones_awarded ?? 0}`);
    State.suggestions = null;
    await doRefresh(false);
    await loadSuggestions();
    if ($('#tree-dialog').open) openTree($('#tree-dialog-body').dataset.zone);
  } catch (e) {
    if (e.status === 409) {
      toast(e.friendlyMessage || '存档已在别处更新，已为你刷新', true);
      await doRefresh(false);
    }
    else toast(e.message || '完成失败', true);
    btn.disabled = false; btn.textContent = old;
  }
}

async function onSettle() {
  if (!State.game) return;
  const ok = await confirmDialog({ title: '结算今天', text: '会按已完成的记录结算今日的侵蚀；已完成的不会被重复扣。重复结算同一天不会扣两次。', okText: '结算' });
  if (!ok) return;
  loading(true);
  try {
    const r = await api('/game/daily/settle', { method: 'POST', body: JSON.stringify({ base_version: State.game.version, device_id: 'web' }) });
    if (r.already_settled) toast('今天已经结算过了');
    else toast('今日已结算');
    await doRefresh(false);
  } catch (e) { toast(e.friendlyMessage || e.message || '结算失败', true); }
  finally { loading(false); }
}

async function sendFeedback(btn) {
  const { fb, sid, zone } = btn.dataset;
  try {
    await api('/suggestions/feedback', { method: 'POST', body: JSON.stringify({ suggestion_id: sid, zone, outcome: fb }) });
    State.feedback[sid] = fb;
    renderAdvice();
    toast(fb === 'acted' ? '记下了，会用来改进建议' : '好的，先不打扰');
  } catch (e) { toast(e.message || '提交失败', true); }
}

/* ---------------- 树详情 ---------------- */
function openTree(zoneId) {
  if (!State.game) return;
  const z = ZONE_MAP[zoneId] || { name: zoneId, color: '#999', hint: '' };
  const t = (State.game.grove?.trees || []).find(x => x.zone === zoneId) || {};
  const zs = (State.game.zones || []).find(x => x.zone === zoneId) || {};
  const tasks = (State.game.tasks_today || []).filter(x => x.zone === zoneId);
  const body = $('#tree-dialog-body');
  body.dataset.zone = zoneId;
  body.innerHTML = `
    <div class="sheet-head">
      <div class="sheet-art">${treeSVG(t.stage || 'seedling', t.health ?? 100, 'sheet')}</div>
      <div class="sheet-title">
        <h3>${esc(z.name)}</h3>
        <p>${STAGE_LABEL[t.stage] || ''} · ${STAGE_DESC[t.stage] || ''} · ${STATUS_LABEL[zs.state] || '绿灯'}</p>
      </div>
      <button class="icon-btn sheet-close" aria-label="关闭" data-close-dialog>
        <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>
      </button>
    </div>
    <div class="kv">
      <div><div class="k">健康度</div><div class="v">${t.health ?? '—'}</div></div>
      <div><div class="k">侵蚀</div><div class="v">${t.erosion ?? '—'}</div></div>
      <div><div class="k">连续</div><div class="v">${t.streak_days ?? 0}<span class="small muted"> 天</span></div></div>
    </div>
    <p class="small muted">上次照顾：${t.last_tended ? fmtDate(t.last_tended) : '还没有记录'}　·　${esc(z.hint)}</p>
    <div class="panel-head" style="margin-top:18px"><h3>这个分区的任务</h3></div>
    <div class="task-list">${tasks.length ? tasks.map(x => taskRow(x)).join('') : '<p class="muted small">今天没有这个分区的任务。</p>'}</div>
    ${zs.red ? `<div class="banner banner-warn" style="margin-top:14px">这棵树现在需要照顾。侵蚀到 80 以上时，打卡不会降低侵蚀，请按就医提示处理后再回来。</div>` : ''}
  `;
  $('#tree-dialog').showModal();
}

/* ---------------- 导入 / 导出 ---------------- */
async function exportSave() {
  try {
    const p = await api('/sync/pull');
    downloadJson(p.save, `fortresslife-save-${new Date().toISOString().slice(0, 10)}.json`);
    toast('存档已下载');
  } catch (e) { toast(e.message || '导出失败', true); }
}
async function exportBackup() {
  try {
    const b = await api('/me/backup');
    downloadJson(b, `fortresslife-backup-${new Date().toISOString().slice(0, 10)}.json`);
    toast('备份已下载');
  } catch (e) { toast(e.message || '导出失败', true); }
}
function downloadJson(obj, name) {
  const blob = new Blob([JSON.stringify(obj, null, 2)], { type: 'application/json' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob); a.download = name; a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
}

const SAVE_ZONE_IDS = ['sleep', 'strength', 'nutrition', 'surface', 'mind', 'posture'];
const SAVE_REQUIRED = {
  schemaVersion: 'number', saveId: 'string', createdAt: 'number', lastSavedAt: 'number',
  profile: 'object', clock: 'object', zones: 'array', wallet: 'object', levels: 'object',
};
/** 按 game_save.py 的真实 schema 预校验；只陈述事实，不编造修复。 */
function validateSaveShape(s) {
  const problems = [];
  if (!s || typeof s !== 'object' || Array.isArray(s)) return ['这个文件不是有效的存档对象'];
  for (const [field, kind] of Object.entries(SAVE_REQUIRED)) {
    const v = s[field];
    if (v === undefined || v === null) { problems.push(`缺少存档字段 ${field}`); continue; }
    if (kind === 'array') { if (!Array.isArray(v)) problems.push(`字段 ${field} 不是数组`); }
    else if (kind === 'object') {
      if (typeof v !== 'object' || Array.isArray(v)) problems.push(`字段 ${field} 不是对象`);
    } else if (typeof v !== kind || (kind === 'number' && typeof v === 'boolean')) {
      problems.push(`字段 ${field} 不是 ${kind}`);
    }
  }
  if (Array.isArray(s.zones)) {
    if (s.zones.length !== 6) problems.push('分区必须恰好 6 个');
    const seen = new Set();
    for (const z of s.zones) {
      if (!z || typeof z !== 'object' || !SAVE_ZONE_IDS.includes(z.zoneId)) {
        problems.push('存在未知的分区');
        continue;
      }
      if (seen.has(z.zoneId)) problems.push(`分区 ${z.zoneId} 重复`);
      seen.add(z.zoneId);
      if (!Number.isInteger(z.erosion) || z.erosion < 0 || z.erosion > 100) {
        problems.push(`分区 ${z.zoneId} 的侵蚀值必须是 0..100 的整数`);
      }
    }
    for (const id of SAVE_ZONE_IDS) if (!seen.has(id)) problems.push(`缺少分区 ${id}`);
  }
  return problems;
}
/** 把后端 422 的 detail 翻译成中文陈述句，不吞原始信息。 */
function friendlySaveError(detail) {
  if (typeof detail === 'string') {
    let s = detail;
    s = s.replace('save is missing required GameSave field: ', '缺少存档字段 ');
    s = s.replace(/save field (\w+) must be a (\w+)/, '存档字段 $1 不是 $2');
    s = s.replace('save.zones must contain exactly 6 entries (one per zone)', '分区必须恰好 6 个');
    s = s.replace(/save\.zones\[(\w+)\]\.erosion must be an integer in 0\.\.100/,
                  '分区 $1 的侵蚀值必须是 0..100 的整数');
    s = s.replace(/save\.zones entry has unknown zoneId: (.*)/, '存在未知的分区：$1');
    s = s.replace(/save\.zones contains duplicate zoneId: (.*)/, '分区重复：$1');
    s = s.replace(/save\.zones is missing zones: (.*)/, '缺少分区：$1');
    s = s.replace('save must be a JSON object (GameSave)', '这个文件不是有效的存档对象');
    return s;
  }
  if (detail && typeof detail === 'object' && Array.isArray(detail.errors)) {
    return detail.errors.map(String).join('；');
  }
  return '这个文件不是有效的 FortressLife 存档';
}

async function onImportFile(e) {
  const file = e.target.files?.[0];
  e.target.value = '';
  if (!file) return;
  let save;
  try { save = JSON.parse(await file.text()); }
  catch { toast('这个文件不是有效的 JSON', true); return; }
  // 兼容整体备份（含 save 字段）与纯存档
  if (save && save.save && typeof save.save === 'object') save = save.save;
  if (!save || typeof save !== 'object' || !save.schemaVersion) { toast('看起来不像 FortressLife 存档', true); return; }
  const problems = validateSaveShape(save);
  if (problems.length) {
    toast('这个存档不是有效的 FortressLife 存档：' + problems.slice(0, 3).join('；'), true);
    return;
  }

  let version = 0;
  try {
    const st = await api('/sync/status');
    if (st.has_save) {
      const ok = await confirmDialog({ title: '覆盖服务器存档？', text: `服务器上已有存档（版本 ${st.version}）。导入会用你选择的文件覆盖它（变成版本 ${st.version + 1}），旧版本无法自动恢复。`, okText: '覆盖导入' });
      if (!ok) return;
      version = st.version;
    }
  } catch (err) { toast(err.message, true); return; }

  loading(true);
  try {
    await api('/sync/push', { method: 'POST', body: JSON.stringify({ version, device_id: 'web-import', client_updated_at: save.lastSavedAt, save }) });
    toast('存档已导入');
    State.game = null; State.ledger = null; State.suggestions = null;
    await loadAll();
    showView('forest');
  } catch (err) {
    toast(err.status === 422 ? friendlySaveError(err.detail) : (err.friendlyMessage || err.message), true);
  } finally { loading(false); }
}

/* ---------------- 账号 ---------------- */
function logout(notify) {
  // 幂等：401 刷新失败可能并发触发多次，避免重复清令牌/重复弹登录页。
  if (signedOut) return;
  signedOut = true;
  clearTokens(); State.user = null; State.game = null;
  if (notify) toast('已退出');
  showAuth();
}

async function onDeleteAccount() {
  const email = State.user?.email || '';
  const ok = await confirmDialog({
    title: '删除账号与全部数据',
    text: '这会永久删除你的账号、存档、同步历史、游戏记录与通知设置，无法恢复。请输入你的邮箱确认。',
    okText: '永久删除', needInput: true, inputLabel: `输入 ${email} 确认`,
  });
  if (!ok) return;
  const typed = $('#confirm-input').value.trim();
  if (typed !== email) { toast('邮箱不一致，已取消', true); return; }
  loading(true);
  try {
    await api('/me', { method: 'DELETE', body: JSON.stringify({ confirm: typed }) });
    toast('账号已删除');
    logout(false);
  } catch (e) { toast(e.message || '删除失败', true); }
  finally { loading(false); }
}

/* ---------------- 通用确认框 ---------------- */
function confirmDialog({ title, text = '', okText = '确认', needInput = false, inputLabel = '' }) {
  return new Promise(resolve => {
    const dlg = $('#confirm-dialog');
    $('#confirm-title').textContent = title;
    $('#confirm-text').textContent = text;
    $('#confirm-field').hidden = !needInput;
    $('#confirm-field-label').textContent = inputLabel;
    $('#confirm-input').value = '';
    $('#confirm-ok').textContent = okText;
    const done = (val) => { dlg.removeEventListener('close', onClose); resolve(val); };
    const onClose = () => done(dlg.returnValue === 'ok');
    dlg.addEventListener('close', onClose);
    dlg.returnValue = '';
    dlg.showModal();
    if (needInput) setTimeout(() => $('#confirm-input').focus(), 50);
  });
}

/* 关闭按钮（委托） */
document.addEventListener('click', (e) => {
  if (e.target.closest('[data-close-dialog]')) $('#tree-dialog').close();
});
