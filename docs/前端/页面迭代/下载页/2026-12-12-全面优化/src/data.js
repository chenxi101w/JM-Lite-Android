/* 下载任务假数据（原型 fixture）。state: downloading | paused | done | failed */
const TASKS = [
  { id: 1, title: '海贼王 第1120话 · 罗杰的宝藏', author: '尾田荣一郎', state: 'downloading', pct: 68, speed: '2.4 MB/s', eta: '00:42', hue: 1 },
  { id: 2, title: '进击的巨人 最终季 · 归来', author: '谏山创', state: 'downloading', pct: 34, speed: '1.1 MB/s', eta: '03:18', hue: 2 },
  { id: 3, title: '咒术回战 第271话 · 宿傩', author: '芥见下下', state: 'done', pct: 100, speed: '已完成', eta: '—', hue: 3 },
  { id: 4, title: '鬼灭之刃 柱训练篇 · 水柱', author: '吾峠呼世晴', state: 'failed', pct: 12, speed: '网络中断', eta: '重试', hue: 4 },
  { id: 5, title: '葬送的芙莉莲 第59话 · 旅途', author: '山田钟人', state: 'downloading', pct: 91, speed: '3.0 MB/s', eta: '00:09', hue: 5 },
  { id: 6, title: '电锯人 第2部 · 学园', author: '藤本树', state: 'done', pct: 100, speed: '已完成', eta: '—', hue: 6 }
];
