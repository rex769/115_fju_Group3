import { Router } from 'express';
import { HttpError, validationError } from '../errors.js';

const router = Router();

const TIMEOUT_MS = 5000;
const USER_AGENT = 'FreshButler/1.0';

const str = (v) => (typeof v === 'string' && v.trim() ? v.trim() : typeof v === 'number' ? String(v) : null);
const pick = (obj, keys) => {
  for (const k of keys) {
    const v = str(obj?.[k]);
    if (v) return v;
  }
  return null;
};

/**
 * 解析組員的全聯 API 回應。正式格式為最上層 {name, spec, image, category, ...}；
 * 為了相容也接受 data/result/product 底下（或陣列第一筆）的 name/productName/title/商品名稱 等欄位。
 * 只挑出需要的欄位，絕不轉傳 raw。
 */
function normalizePxgo(json) {
  const candidates = [json];
  for (const k of ['data', 'result', 'product']) {
    const v = json?.[k];
    if (Array.isArray(v)) candidates.push(v[0]);
    else if (v && typeof v === 'object') {
      candidates.push(v);
      if (v.product && typeof v.product === 'object') candidates.push(v.product);
    }
  }
  for (const c of candidates) {
    if (!c || typeof c !== 'object') continue;
    const name = pick(c, ['name', 'productName', 'title', '商品名稱']);
    if (name) {
      return {
        name,
        spec: pick(c, ['spec', 'specification', 'size', '規格']),
        brand: pick(c, ['brand', 'brandName', '品牌']),
        category: pick(c, ['category', '分類']),
        image: pick(c, ['image', 'imageUrl', 'image_url']),
      };
    }
  }
  return null;
}

/**
 * 查一個來源。回傳 {found:true,...} / {found:false} / {error:true}（網路或上游錯誤）。
 */
async function lookup(url, normalize) {
  try {
    const res = await fetch(url, {
      headers: { 'User-Agent': USER_AGENT, Accept: 'application/json' },
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
    if (res.status === 404) return { found: false };
    if (!res.ok) return { error: true };
    const json = await res.json().catch(() => null);
    if (json === null) return { error: true };
    const hit = normalize(json);
    return hit ? { found: true, ...hit } : { found: false };
  } catch {
    return { error: true };
  }
}

function normalizeOff(json) {
  const p = json?.product;
  if (json?.status !== 1 || !p) return null;
  const name = pick(p, ['product_name_zh_tw', 'product_name_zh', 'product_name', 'generic_name']);
  if (!name) return null;
  const brand = str(p.brands)?.split(',')[0].trim() ?? null;
  return { name, spec: str(p.quantity), brand, category: null, image: null };
}

router.get('/barcode/:code', async (req, res) => {
  const { code } = req.params;
  if (!/^\d{8,14}$/.test(code)) throw validationError({ code: '條碼須為 8–14 位數字' });

  const sources = [];
  const pxgo = process.env.PXGO_BARCODE_URL;
  if (pxgo && pxgo.includes('{code}')) {
    sources.push({ source: 'pxgo', url: pxgo.replaceAll('{code}', code), normalize: normalizePxgo });
  }
  // OFF_PRODUCT_URL 只供測試替換成本機假伺服器
  const off =
    process.env.OFF_PRODUCT_URL ||
    'https://world.openfoodfacts.org/api/v2/product/{code}.json?fields=product_name,product_name_zh,product_name_zh_tw,generic_name,quantity,brands';
  sources.push({ source: 'openfoodfacts', url: off.replaceAll('{code}', code), normalize: normalizeOff });

  // 依序查詢：任一來源出錯或查無資料都繼續查下一個；全部出錯才回 502，全部查無才回 404
  let failures = 0;
  for (const s of sources) {
    const r = await lookup(s.url, s.normalize);
    if (r.found) {
      return res.json({
        found: true,
        name: r.name,
        spec: r.spec,
        brand: r.brand,
        source: s.source,
        category: r.category,
        image: r.image,
      });
    }
    if (r.error) failures++;
  }
  if (failures === sources.length) {
    throw new HttpError(502, 'barcode_upstream_error', '條碼查詢服務暫時無法使用，請手動輸入');
  }
  res.status(404).json({ found: false });
});

export default router;
