export const MIN_ID = 5;
export const MAX_ID = 10;

function normalize(text) {
  return String(text ?? '')
    .normalize('NFKC')
    .replace(/[０-９]/g, ch => String.fromCharCode(ch.charCodeAt(0) - 0xFEE0));
}

function validId(raw) {
  if (!/^\d{5,10}$/.test(raw)) return null;
  const id = Number(raw);
  // 与 App 的 Int 专辑 id 对齐：10 位但超过 Int.MAX_VALUE 无法进入下载链路。
  if (!Number.isSafeInteger(id) || id <= 0 || id > 2_147_483_647) return null;
  if (/^(?:19|20)\d{6}$/.test(raw)) {
    const y = Number(raw.slice(0, 4));
    const m = Number(raw.slice(4, 6));
    const d = Number(raw.slice(6, 8));
    if (y >= 1900 && y <= 2100 && m >= 1 && m <= 12 && d >= 1 && d <= 31) return null;
  }
  return id;
}

function isEpisodeContext(text, start, end) {
  const before = text.slice(Math.max(0, start - 3), start);
  const after = text.slice(end, end + 3);
  return /第\s*$/.test(before) && /^\s*[话话章节回]/.test(after) ||
    /(?:第|chapter|ch\.?)\s*$/i.test(before) ||
    /^\s*(?:话|章节| chapter|ch\.?)\b/i.test(after);
}

export function extractJmIds(input) {
  const text = normalize(input).slice(0, 20_000);
  if (!text.trim()) return { candidates: [], explicit: false, truncated: false };
  const found = new Map();
  const add = (raw, explicit) => {
    const id = validId(raw);
    if (id != null && !found.has(id)) found.set(id, { id, explicit });
  };
  const explicitPatterns = [
    /(?:https?:\/\/)?[^\s]*?\/album\/(\d{5,10})(?:[/?#\s]|$)/gi,
    /\bJM[\s\-_:：#]*(\d{5,10})\b/gi,
    /(?:JM|禁漫)\s*号\s*[:：]?\s*(\d{5,10})/gi,
  ];
  for (const re of explicitPatterns) {
    for (const m of text.matchAll(re)) add(m[1], true);
  }
  const explicit = [...found.values()];
  if (explicit.length) {
    return {
      candidates: explicit.slice(0, 5).map(x => x.id),
      explicit: true,
      truncated: explicit.length > 5,
    };
  }

  const bareRe = /(?<!\d)(\d{5,10})(?!\d)/g;
  for (const m of text.matchAll(bareRe)) {
    const start = m.index ?? 0;
    const end = start + m[0].length;
    if (isEpisodeContext(text, start, end)) continue;
    add(m[1], false);
  }
  const all = [...found.values()];
  return {
    candidates: all.slice(0, 5).map(x => x.id),
    explicit: false,
    truncated: all.length > 5,
  };
}
