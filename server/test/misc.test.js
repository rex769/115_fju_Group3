import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import http from 'node:http';
import { once } from 'node:events';
import { startServer } from './helpers.js';

let t, user, mock;
// 假的上游：依路徑決定回應，不連外網
const routes = new Map();
before(async () => {
  delete process.env.AI_API_KEY;
  mock = http.createServer((req, res) => {
    const handler = routes.get(req.url.split('?')[0]);
    if (!handler) {
      res.writeHead(404, { 'content-type': 'application/json' });
      return res.end('{"status":0}');
    }
    const [status, body] = handler;
    res.writeHead(status, { 'content-type': 'application/json' });
    res.end(JSON.stringify(body));
  });
  mock.listen(0, '127.0.0.1');
  await once(mock, 'listening');
  t = await startServer();
  user = await t.register('misc');
});
after(async () => {
  await t?.close();
  mock?.close();
});

const mockBase = () => `http://127.0.0.1:${mock.address().port}`;

test('recipes: ~12 dishes, 3–6 steps, tags with basis, demo ingredients present', async () => {
  const r = await t.api('GET', '/recipes', { token: user.token });
  assert.equal(r.status, 200);
  const items = r.body.items;
  assert.ok(items.length >= 12);
  for (const rec of items) {
    assert.ok(Number.isInteger(rec.id) && rec.title && rec.description && rec.category && rec.minutes > 0);
    assert.ok(rec.steps.length >= 3 && rec.steps.length <= 6, rec.title);
    assert.ok(rec.ingredients.length > 0);
    for (const ing of rec.ingredients) {
      assert.equal(typeof ing.name, 'string');
      assert.equal(typeof ing.amount, 'string');
      assert.ok(Array.isArray(ing.keywords) && ing.keywords.length > 0);
      assert.equal(typeof ing.optional, 'boolean');
    }
    for (const tag of rec.tags) assert.ok(tag.label && tag.basis, rec.title);
  }
  const names = items.flatMap((rec) => rec.ingredients.map((i) => i.name)).join(',');
  for (const kw of ['菠菜', '葡萄柚', '楊桃', '紅麴']) assert.ok(names.includes(kw), kw);
  assert.equal((await t.api('GET', '/recipes')).status, 401);
});

test('barcode: invalid code → 400; requires login', async () => {
  for (const code of ['abc', '1234567', '123456789012345', '12345678a']) {
    const r = await t.api('GET', `/barcode/${code}`, { token: user.token });
    assert.equal(r.status, 400, code);
    assert.equal(r.body.error, 'validation_error');
    assert.ok(r.body.fields.code);
  }
  assert.equal((await t.api('GET', '/barcode/4719783003035')).status, 401);
});

test('barcode: pxgo hit is normalized (no raw), fallback chain to Open Food Facts', async () => {
  process.env.PXGO_BARCODE_URL = `${mockBase()}/px/barcode/{code}`;
  process.env.OFF_PRODUCT_URL = `${mockBase()}/off/{code}.json`;

  // 1. pxgo 有資料（組員 API 的實際格式）
  routes.set('/px/barcode/4719783003035', [
    200,
    {
      shopNo: '025700', barcode: '4719783003035', name: '測試鮮乳', spec: '936ml', price: 95, listPrice: 99,
      promo: null, stock: 3, image: 'https://img.example/p.jpg', category: '乳品', raw: { secret: 'x' },
    },
  ]);
  let r = await t.api('GET', '/barcode/4719783003035', { token: user.token });
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, {
    found: true, name: '測試鮮乳', spec: '936ml', brand: null, source: 'pxgo', category: '乳品', image: 'https://img.example/p.jpg',
  });

  // 2. pxgo 查無 → Open Food Facts 有
  routes.set('/px/barcode/11111111', [404, { error: '查無此條碼' }]);
  routes.set('/off/11111111.json', [200, { status: 1, product: { product_name: 'Oat Milk', quantity: '1 L', brands: 'Oatly, X' } }]);
  r = await t.api('GET', '/barcode/11111111', { token: user.token });
  assert.equal(r.status, 200);
  assert.equal(r.body.source, 'openfoodfacts');
  assert.equal(r.body.name, 'Oat Milk');
  assert.equal(r.body.spec, '1 L');
  assert.equal(r.body.brand, 'Oatly');

  // 3. pxgo 502 → OFF 也有資料
  routes.set('/px/barcode/22222222', [502, { error: 'upstream' }]);
  routes.set('/off/22222222.json', [200, { status: 1, product: { product_name_zh: '豆漿' } }]);
  r = await t.api('GET', '/barcode/22222222', { token: user.token });
  assert.equal(r.status, 200);
  assert.equal(r.body.name, '豆漿');

  // 4. pxgo 出錯、OFF 查無 → 404（不是全部出錯）
  routes.set('/px/barcode/33333333', [502, { error: 'upstream' }]);
  r = await t.api('GET', '/barcode/33333333', { token: user.token });
  assert.equal(r.status, 404);
  assert.deepEqual(r.body, { found: false });

  // 5. 兩邊都查無 → 404
  r = await t.api('GET', '/barcode/44444444', { token: user.token });
  assert.equal(r.status, 404);
  assert.deepEqual(r.body, { found: false });

  // 6. 兩邊都出錯 → 502
  routes.set('/px/barcode/55555555', [500, {}]);
  routes.set('/off/55555555.json', [503, {}]);
  r = await t.api('GET', '/barcode/55555555', { token: user.token });
  assert.equal(r.status, 502);
  assert.equal(r.body.error, 'barcode_upstream_error');

  // 7. pxgo 連不上（網路錯誤）→ OFF
  process.env.PXGO_BARCODE_URL = 'http://127.0.0.1:1/barcode/{code}';
  r = await t.api('GET', '/barcode/11111111', { token: user.token });
  assert.equal(r.status, 200);
  assert.equal(r.body.source, 'openfoodfacts');

  delete process.env.PXGO_BARCODE_URL;
  delete process.env.OFF_PRODUCT_URL;
});

const tinyJpeg = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01]).toString('base64');

test('vision: input validation', async () => {
  const cases = [
    [{ imageBase64: tinyJpeg, mediaType: 'image/gif' }, 'mediaType'],
    [{ imageBase64: '', mediaType: 'image/jpeg' }, 'imageBase64'],
    [{ imageBase64: '這不是base64!!', mediaType: 'image/jpeg' }, 'imageBase64'],
    [{ imageBase64: tinyJpeg, mediaType: 'image/png' }, 'mediaType'],
    [{ mediaType: 'image/jpeg' }, 'imageBase64'],
  ];
  for (const [body, field] of cases) {
    const r = await t.api('POST', '/vision/recognize', { token: user.token, body });
    assert.equal(r.status, 400, JSON.stringify(body).slice(0, 80));
    assert.equal(r.body.error, 'validation_error');
    assert.ok(r.body.fields[field], `${field}: ${JSON.stringify(r.body.fields)}`);
  }
  // 解碼後超過 5 MB
  const big = Buffer.alloc(5 * 1024 * 1024 + 10);
  big[0] = 0xff; big[1] = 0xd8; big[2] = 0xff;
  const r = await t.api('POST', '/vision/recognize', { token: user.token, body: { imageBase64: big.toString('base64'), mediaType: 'image/jpeg' } });
  assert.equal(r.status, 400);
  assert.ok(r.body.fields.imageBase64);
});

test('vision without AI_API_KEY → 503 vision_unavailable', async () => {
  const r = await t.api('POST', '/vision/recognize', {
    token: user.token,
    body: { imageBase64: `data:image/jpeg;base64,${tinyJpeg}`, mediaType: 'image/jpeg' },
  });
  assert.equal(r.status, 503);
  assert.equal(r.body.error, 'vision_unavailable');
  assert.equal(typeof r.body.message, 'string');
  assert.equal((await t.api('POST', '/vision/recognize', { body: { imageBase64: tinyJpeg, mediaType: 'image/jpeg' } })).status, 401);
});

test('vision: first model fails → next model; fenced JSON is parsed; all fail → 502', async () => {
  const seen = [];
  const ai = http.createServer((req, res) => {
    let body = '';
    req.on('data', (c) => (body += c));
    req.on('end', () => {
      const j = JSON.parse(body);
      seen.push({ model: j.model, auth: req.headers['x-api-key'], image: j.messages[0].content[0].source.media_type });
      if (j.model === 'bad-model') { res.writeHead(403, { 'content-type': 'application/json' }); return res.end('{"error":{"code":403}}'); }
      const content = '```json\n{"candidates":[{"name":"鮮乳","quantity":1,"unit":"瓶","expiryText":"2026.12.05","confidence":"high"},{"name":"雞蛋"}],"uncertain":false,"note":""}\n```';
      res.writeHead(200, { 'content-type': 'application/json' });
      res.end(JSON.stringify({ type: 'message', role: 'assistant', content: [{ type: 'thinking', thinking: '' }, { type: 'text', text: content }] }));
    });
  }).listen(0);
  await once(ai, 'listening');
  Object.assign(process.env, { AI_API_KEY: 'test-key', AI_BASE_URL: `http://127.0.0.1:${ai.address().port}/v1`, AI_MODELS: 'bad-model,good-model' });
  try {
    const body = { imageBase64: tinyJpeg, mediaType: 'image/jpeg' };
    const r = await t.api('POST', '/vision/recognize', { token: user.token, body });
    assert.equal(r.status, 200, JSON.stringify(r.body));
    assert.deepEqual(seen.map((s) => s.model), ['bad-model', 'good-model']);
    assert.equal(seen[1].auth, 'test-key');
    assert.equal(seen[1].image, 'image/jpeg');
    assert.equal(r.body.candidates[0].name, '鮮乳');
    assert.equal(r.body.candidates[1].confidence, 'low'); // 缺欄位 → 保守預設
    assert.equal(r.body.candidates[1].quantity, null);
    assert.equal(r.body.uncertain, false);

    process.env.AI_MODELS = 'bad-model';
    const fail = await t.api('POST', '/vision/recognize', { token: user.token, body });
    assert.equal(fail.status, 502);
    assert.equal(fail.body.error, 'vision_upstream_error');
  } finally {
    for (const k of ['AI_API_KEY', 'AI_BASE_URL', 'AI_MODELS']) delete process.env[k];
    ai.close();
  }
});
