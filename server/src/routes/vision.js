import { Router } from 'express';
import { z } from 'zod';
import { HttpError, validationError } from '../errors.js';
import { parse } from '../validate.js';

const router = Router();

// OpenAI 相容的 AI gateway（預設為組員架設的 gcli antigravity 端點），金鑰只放伺服器環境變數
const baseUrl = () => (process.env.AI_BASE_URL || 'https://gcli.whl.tw/antigravity/v1').replace(/\/+$/, '');
// 依序嘗試的模型（逗號分隔，每個只試一次）；antigravity 端點上 -low 是最低思考檔位
const models = () => (process.env.AI_MODELS || 'gemini-3.8-flash-low').split(',').map((m) => m.trim()).filter(Boolean);
const MAX_BYTES = 5 * 1024 * 1024;

const RecognitionSchema = z.object({
  candidates: z.array(
    z.object({
      name: z.string(),
      quantity: z.number().nullable().catch(null),
      unit: z.string().nullable().catch(null),
      expiryText: z.string().nullable().catch(null),
      confidence: z.enum(['high', 'medium', 'low']).catch('low'),
    }),
  ),
  uncertain: z.boolean().catch(true),
  note: z.string().catch(''),
});

const PROMPT = `請辨識這張照片中的食材或食品包裝，用於家庭冰箱的食材登記。
- 列出看得到的每一項食材或商品，名稱一律使用繁體中文（例如「鮮乳」、「雞蛋」、「豆腐」）。
- 若包裝上有清楚可讀的文字，以包裝上的商品名稱為準；數量與單位只填看得出來的（例如 6 顆、1 瓶），看不出來就填 null。
- expiryText 只抄錄包裝上「實際看得到」的有效日期或到期日文字（原樣抄寫）；看不到或看不清楚就填 null，絕對不要推測或自行估算日期。
- confidence：清楚確定填 high，大致可判斷填 medium，猜測成分較高填 low。
- 照片模糊、被遮擋、無法確定品項，或照片中沒有食物時，uncertain 設為 true，並在 note 用一句繁體中文說明原因；否則 uncertain 為 false，note 可簡短補充或留空字串。
只輸出一個 JSON 物件，不要其他文字，格式：
{"candidates":[{"name":string,"quantity":number|null,"unit":string|null,"expiryText":string|null,"confidence":"high"|"medium"|"low"}],"uncertain":boolean,"note":string}`;

const inputSchema = z.object({
  imageBase64: z.string().min(1, '請提供圖片'),
  mediaType: z.enum(['image/jpeg', 'image/png'], 'mediaType 須為 image/jpeg 或 image/png'),
});

const MAGIC = {
  'image/jpeg': (b) => b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff,
  'image/png': (b) => b.length > 8 && b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47,
};

/** 模型有時會包 ```json 圍欄或多講一句話，取出第一個 {...} 再解析。 */
export function extractJson(text) {
  const s = String(text ?? '');
  const a = s.indexOf('{');
  const b = s.lastIndexOf('}');
  if (a < 0 || b <= a) return null;
  try {
    return JSON.parse(s.slice(a, b + 1));
  } catch {
    return null;
  }
}

async function callModel(model, mediaType, data) {
  const r = await fetch(`${baseUrl()}/chat/completions`, {
    method: 'POST',
    headers: { 'content-type': 'application/json', authorization: `Bearer ${process.env.AI_API_KEY}` },
    body: JSON.stringify({
      model,
      response_format: { type: 'json_object' },
      messages: [{
        role: 'user',
        content: [
          { type: 'image_url', image_url: { url: `data:${mediaType};base64,${data}` } },
          { type: 'text', text: PROMPT },
        ],
      }],
    }),
    signal: AbortSignal.timeout(60_000),
  });
  if (!r.ok) throw new Error(`status ${r.status}`);
  const j = await r.json();
  const parsed = RecognitionSchema.safeParse(extractJson(j.choices?.[0]?.message?.content));
  if (!parsed.success) throw new Error('unparseable');
  return parsed.data;
}

router.post('/vision/recognize', async (req, res) => {
  const input = parse(inputSchema, req.body);
  // 允許 data URL 前綴與換行
  const data = input.imageBase64.replace(/^data:[^;,]+;base64,/, '').replace(/\s+/g, '');
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(data)) throw validationError({ imageBase64: '圖片不是有效的 Base64 格式' });
  const bytes = Buffer.from(data, 'base64');
  if (bytes.length > MAX_BYTES) throw validationError({ imageBase64: '圖片解碼後不可超過 5 MB' });
  if (!MAGIC[input.mediaType](bytes)) throw validationError({ mediaType: '圖片內容與 mediaType 不符' });

  if (!process.env.AI_API_KEY) {
    throw new HttpError(503, 'vision_unavailable', '拍照辨識目前未啟用，請改用手動輸入或條碼');
  }
  for (const model of models()) {
    try {
      const out = await callModel(model, input.mediaType, data);
      return res.json({ candidates: out.candidates, uncertain: out.uncertain, note: out.note });
    } catch (err) {
      // 不記錄圖片或金鑰，只記模型與原因
      console.error(`[vision] ${model} failed: ${err?.name === 'TimeoutError' ? 'timeout' : err?.message}`);
    }
  }
  throw new HttpError(502, 'vision_upstream_error', '辨識服務暫時無法使用，請稍後再試或改用手動輸入');
});

export default router;
