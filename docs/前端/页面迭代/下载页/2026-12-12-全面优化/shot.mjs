/* 出图脚本：明确控制 data-orient / data-theme，产出 横屏亮色 / 竖屏亮色 / 夜读 三张截图。
   用法：node shot.mjs  （node 用 PATH 里的）*/
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const { launchChrome, openPage, shutdownChrome, toFileUrl, sleep } =
  await import(pathToFileURL('E:/3-工具/2-体检/ui-probe/cdp.mjs').href);

const HTML = path.join(HERE, 'index.html');
const SHOTS = path.join(HERE, 'shots');
fs.mkdirSync(SHOTS, { recursive: true });

const ch = await launchChrome({ width: 1500, height: 1400 });
try {
  const pg = await openPage(ch.wsUrl, toFileUrl(HTML));
  async function shot(name, orient, theme) {
    await pg.eval(
      '(()=>{document.documentElement.setAttribute("data-theme",' + JSON.stringify(theme) +
      ');var d=document.querySelector("#device");if(d)d.setAttribute("data-orient",' + JSON.stringify(orient) + ');})()'
    );
    await sleep(320);
    const b = JSON.parse(await pg.eval(
      '(()=>{var r=document.querySelector("#device").getBoundingClientRect();return JSON.stringify({x:r.x,y:r.y,width:r.width,height:r.height});})()'
    ));
    const png = await pg.shot(b);
    fs.writeFileSync(path.join(SHOTS, name), png);
    console.log('shot ' + name + '  ' + Math.round(b.width) + 'x' + Math.round(b.height));
  }
  await shot('01-landscape-clear.png', 'landscape', 'clear');
  await shot('02-portrait-clear.png', 'portrait', 'clear');
  await shot('03-night-portrait.png', 'portrait', 'night');
  await pg.close();
} finally {
  await shutdownChrome(ch);
}
console.log('done');
