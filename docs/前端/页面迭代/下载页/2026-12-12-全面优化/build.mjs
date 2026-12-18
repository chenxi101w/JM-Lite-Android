/* 构建：tokens.css + 哨兵 + app.css 拼进 index.html；函数式 replace 避免 $$ 被吃；产物级 JS 语法自检。 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const SRC = path.join(HERE, 'src');
const tpl = fs.readFileSync(path.join(SRC, 'index.template.html'), 'utf8');
if (!tpl.includes('@@CSS@@') || !tpl.includes('@@JS@@')) {
  console.error('模板缺少 @@CSS@@ / @@JS@@ 占位符'); process.exit(1);
}
const read = f => fs.readFileSync(path.join(SRC, f), 'utf8');
const css = read('tokens.css') + '\n\n/* @@TOKENS_END@@ */\n\n' + read('app.css');
const js = ['data.js', 'app.js'].map(read).join('\n\n');

try { new Function(js); } catch (e) { console.error('JS 语法错误：' + e.message); process.exit(1); }

const out = tpl.replace('@@CSS@@', () => css).replace('@@JS@@', () => js);
const dst = path.join(HERE, 'index.html');
fs.writeFileSync(dst, out, 'utf8');

const built = fs.readFileSync(dst, 'utf8');
const m = built.match(/<script>([\s\S]*)<\/script>/);
if (!m) { console.error('产物里找不到 script 块'); process.exit(1); }
try { new Function(m[1]); } catch (e) { console.error('产物 JS 语法错误：' + e.message); process.exit(1); }
console.log('built ' + dst + '  ' + (Buffer.byteLength(out, 'utf8') / 1024).toFixed(1) + ' KB  ✓ 产物语法自检通过');
