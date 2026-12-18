/* 下载页交互：筛选 / 暂停-继续 / 全选。零色值字面量，图标内联 SVG。 */
const $ = (s, r) => (r || document).querySelector(s);
const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));

/* 内联 SVG 图标集（stroke=currentColor；无 emoji、无字符图标） */
const ICO = {
  back: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M15 18l-6-6 6-6"/></svg>',
  total: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 6h16M4 12h16M4 18h16"/></svg>',
  downloading: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M12 7v6m0 0l-2.5-2.5M12 13l2.5-2.5M8 17h8"/></svg>',
  paused: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M10 9v6M14 9v6"/></svg>',
  done: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M8 12.5l2.5 2.5L16 9.5"/></svg>',
  failed: '<svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M12 8v5M12 16h.01"/></svg>',
  retry: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M20 11a8 8 0 1 0-2.3 5.7M20 5v6h-6"/></svg>',
  open: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 7h6l2 2h10v9H3z"/></svg>',
  del: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 7h14M9 7V5h6v2M7 7l1 13h8l1-13M10 11v5M14 11v5"/></svg>',
  book: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 5h7v14H4zM13 5h7v14h-7z"/></svg>'
};
const STATE_LABEL = { downloading: '下载中', paused: '已暂停', done: '已完成', failed: '失败' };
let currentFilter = 'all';

function coverHue(n) {
  return 'cover-hue-' + ((n % 6) + 1);
}

function cardHtml(t) {
  const pauseAct = t.state === 'paused' ? 'resume' : 'pause';
  const pauseLabel = t.state === 'paused' ? '继续' : '暂停';
  return [
    '<article class="download-card" data-id="', t.id, '" data-state="', t.state, '">',
      '<div class="dl-cover ', coverHue(t.hue), '">', ICO.book, '</div>',
      '<div class="dl-info">',
        '<div class="dl-row1">',
          '<span class="dl-title">', t.title, '</span>',
          '<span class="badge" data-state="', t.state, '">',
            '<span class="badge-ico">', ICO[t.state] || ICO.downloading, '</span>',
            '<span class="badge-text">', STATE_LABEL[t.state] || '下载中', '</span>',
          '</span>',
        '</div>',
        '<div class="dl-meta">', t.author, ' · ', t.speed, ' · 剩余 ', t.eta, '</div>',
        '<div class="dl-row2">',
          '<div class="progress-track"><div class="progress-fill" style="width:', t.pct, '%"></div></div>',
          '<span class="dl-pct">', t.pct, '%</span>',
        '</div>',
        '<div class="dl-actions">',
          '<button class="dl-act" data-act="', pauseAct, '" data-id="', t.id, '">', ICO.downloading, '<span class="act-label">', pauseLabel, '</span></button>',
          '<button class="dl-act" data-act="retry" data-id="', t.id, '">', ICO.retry, '<span class="act-label">重试</span></button>',
          '<button class="dl-act" data-act="open" data-id="', t.id, '">', ICO.open, '<span class="act-label">目录</span></button>',
          '<button class="dl-act danger" data-act="delete" data-id="', t.id, '">', ICO.del, '<span class="act-label">删除</span></button>',
        '</div>',
      '</div>',
    '</article>'
  ].join('');
}

function renderList() {
  const list = $('#downloadList');
  if (!list) return;
  const show = TASKS.filter(function (t) {
    if (currentFilter === 'all') return true;
    if (currentFilter === 'downloading') return t.state === 'downloading' || t.state === 'paused';
    if (currentFilter === 'done') return t.state === 'done';
    if (currentFilter === 'failed') return t.state === 'failed';
    return true;
  });
  list.innerHTML = show.map(cardHtml).join('');
}

function initStatIcons() {
  $$('.stat-ico').forEach(function (el) {
    el.innerHTML = ICO[el.getAttribute('data-ico')] || ICO.total;
  });
}

document.addEventListener('click', function (e) {
  const t = e.target.closest && e.target.closest('[data-act]');
  if (!t) return;
  const act = t.getAttribute('data-act');
  if (act === 'chip') {
    currentFilter = t.getAttribute('data-filter') || 'all';
    $$('.chip').forEach(function (c) { c.classList.toggle('is-on', c === t); });
    renderList();
    return;
  }
  if (act === 'pause' || act === 'resume') {
    const id = Number(t.getAttribute('data-id'));
    const task = TASKS.find(function (x) { return x.id === id; });
    const card = t.closest('.download-card');
    if (!task || !card) return;
    task.state = (act === 'pause') ? 'paused' : 'downloading';
    const nextAct = task.state === 'paused' ? 'resume' : 'pause';
    const nextLabel = task.state === 'paused' ? '继续' : '暂停';
    card.setAttribute('data-state', task.state);
    const badge = $('.badge', card);
    if (badge) {
      badge.setAttribute('data-state', task.state);
      const bi = $('.badge-ico', badge); if (bi) bi.innerHTML = ICO[task.state] || ICO.downloading;
      const bt = $('.badge-text', badge); if (bt) bt.textContent = STATE_LABEL[task.state];
    }
    t.setAttribute('data-act', nextAct);
    const al = $('.act-label', t); if (al) al.textContent = nextLabel;
    return;
  }
  if (act === 'select-all') {
    t.textContent = (t.textContent === '全选') ? '取消全选' : '全选';
    return;
  }
  /* back / start-all / pause-all / delete-batch / retry / open / delete：原型占位，保持静默 */
});

initStatIcons();
renderList();
