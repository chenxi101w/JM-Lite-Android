import assert from 'node:assert/strict';
import { extractJmIds } from './clipboard-rules.mjs';

const cases = [
  ['@土豆: 1487216', [1487216], false],
  ['JM1487216', [1487216], true],
  ['JM 1487216', [1487216], true],
  ['https://www.jmcomic.com/album/1487216', [1487216], true],
  ['https://jmcomic.com/album/1487216/', [1487216], true],
  ['第 12 话 20261217', [], false],
  ['20261217', [], false],
  ['第1487216话', [], false],
  ['今天 1487216', [1487216], false],
  ['1487216 1487217', [1487216, 1487217], false],
  ['订单 123456789012 不要识别', [], false],
  ['ＪＭ１４８７２１６', [1487216], true],
  ['14872', [14872], false],
  ['1487', [], false],
  ['3000000000', [], false],
  ['', [], false],
];
let passed = 0;
for (const [input, ids, explicit] of cases) {
  const got = extractJmIds(input);
  assert.deepEqual(got.candidates, ids, `ids: ${input}`);
  assert.equal(got.explicit, explicit, `explicit: ${input}`);
  passed++;
}
const many = extractJmIds(Array.from({length: 8}, (_, i) => 100000 + i).join(' '));
assert.equal(many.candidates.length, 5);
assert.equal(many.truncated, true);
passed++;
const long = extractJmIds('JM1487216 ' + '9'.repeat(25000));
assert.deepEqual(long.candidates, [1487216]);
passed++;
console.log(`clipboard-rules: ${passed} assertions OK`);
