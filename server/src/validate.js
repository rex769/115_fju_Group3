import { z } from 'zod';
import { notFound, validationError } from './errors.js';

z.config(z.locales.zhTW());

/** 用 zod schema 驗證；失敗時丟出 400 validation_error，fields 為 {欄位: 訊息}。 */
export function parse(schema, data) {
  const result = schema.safeParse(data);
  if (result.success) return result.data;
  const fields = {};
  for (const issue of result.error.issues) {
    const key = issue.path.length ? issue.path.join('.') : 'body';
    if (!(key in fields)) fields[key] = issue.message;
  }
  throw validationError(fields);
}

function isRealDate(s) {
  const [y, m, d] = s.split('-').map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d));
  return dt.getUTCFullYear() === y && dt.getUTCMonth() === m - 1 && dt.getUTCDate() === d;
}

export const dateStr = z
  .string()
  .regex(/^\d{4}-\d{2}-\d{2}$/, '日期格式須為 YYYY-MM-DD')
  .refine(isRealDate, '日期不存在');

/** 路徑上的整數 ID；格式不對視為找不到 */
export function pathId(value) {
  const n = Number(value);
  if (!/^\d+$/.test(String(value)) || !Number.isSafeInteger(n) || n <= 0) throw notFound();
  return n;
}
export const version = z.number('請帶入目前的 version').int().positive();

const name50 = z.string().trim().min(1, '請輸入名稱').max(50, '名稱最多 50 字');
const quantity = z.number('數量必須是數字').gt(0, '數量必須大於 0').max(99999, '數量不可超過 99999');
const unit = z.string().trim().min(1, '請輸入單位').max(10, '單位最多 10 字');
const note = z.string().max(200, '備註最多 200 字');

const foodFields = {
  name: name50,
  quantity,
  unit,
  location: z.enum(['COLD', 'FROZEN', 'ROOM'], '存放位置須為 COLD、FROZEN 或 ROOM'),
  purchaseDate: dateStr.nullable(),
  expiryDate: dateStr.nullable(),
  note: note.nullable(),
  barcode: z.string().trim().max(32, '條碼最多 32 字').nullable(),
};

export const foodInput = z.object({
  name: foodFields.name,
  quantity: foodFields.quantity,
  unit: foodFields.unit,
  location: foodFields.location,
  purchaseDate: foodFields.purchaseDate.optional(),
  expiryDate: foodFields.expiryDate.optional(),
  note: foodFields.note.optional(),
  barcode: foodFields.barcode.optional(),
});

export const foodPatch = z
  .object({ version, ...Object.fromEntries(Object.entries(foodFields).map(([k, v]) => [k, v.optional()])) })
  .refine((o) => Object.keys(o).some((k) => k !== 'version'), { message: '沒有要修改的欄位', path: ['body'] });

export const disposeInput = z.object({
  action: z.enum(['CONSUMED', 'DISCARDED'], '處理方式須為 CONSUMED 或 DISCARDED'),
  quantity,
  version,
});

export const shoppingInput = z.object({
  name: name50,
  quantity: quantity.default(1),
  unit: unit.default('個'),
  note: note.nullable().default(''),
  source: z.enum(['MANUAL', 'RESTOCK', 'RECIPE', 'HISTORY'], '來源須為 MANUAL、RESTOCK、RECIPE 或 HISTORY').default('MANUAL'),
});

export const shoppingPatch = z
  .object({
    version,
    name: name50.optional(),
    quantity: quantity.optional(),
    unit: unit.optional(),
    note: note.nullable().optional(),
    status: z.enum(['PENDING', 'PURCHASED'], '狀態只能設為 PENDING 或 PURCHASED（入庫請用一鍵入庫）').optional(),
  })
  .refine((o) => Object.keys(o).some((k) => k !== 'version'), { message: '沒有要修改的欄位', path: ['body'] });

export const healthInput = z.object({
  medications: z.array(z.string().trim().min(1, '藥名不可空白').max(50, '藥名最多 50 字')).max(30, '最多 30 種藥'),
  conditions: z.array(z.string().trim().min(1)).max(20),
});
