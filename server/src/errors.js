export class HttpError extends Error {
  /**
   * @param {number} status
   * @param {string} code    API.md 的錯誤代碼
   * @param {string} message 給使用者看的中文訊息
   * @param {object} [extra] 額外欄位（fields、current…）
   */
  constructor(status, code, message, extra = {}) {
    super(message);
    this.status = status;
    this.code = code;
    this.extra = extra;
  }
}

export const notFound = (message = '找不到資料') => new HttpError(404, 'not_found', message);

export const validationError = (fields, message = '輸入資料有誤，請檢查後再試') =>
  new HttpError(400, 'validation_error', message, { fields });

export const versionConflict = (current) =>
  new HttpError(409, 'version_conflict', '資料已被其他人修改，請重新整理後再試', { current });

// 中央錯誤處理：統一回傳 API.md 的錯誤格式。絕不記錄請求內容、權杖、圖片或健康資料。
// eslint-disable-next-line no-unused-vars
export function errorHandler(err, req, res, next) {
  if (err instanceof HttpError) {
    return res.status(err.status).json({ error: err.code, message: err.message, ...err.extra });
  }
  if (err?.type === 'entity.parse.failed') {
    return res.status(400).json({ error: 'validation_error', message: 'JSON 格式錯誤', fields: { body: 'JSON 格式錯誤' } });
  }
  if (err?.type === 'entity.too.large') {
    return res.status(413).json({ error: 'payload_too_large', message: '上傳資料太大' });
  }
  // 只記錄錯誤訊息與代碼，不記錄 pg 的 detail（可能含參數值）
  console.error(`[error] ${req.method} ${req.path}: ${err?.code ?? ''} ${err?.message ?? err}`);
  if (err?.stack && process.env.NODE_ENV !== 'production') console.error(err.stack);
  return res.status(500).json({ error: 'internal_error', message: '伺服器發生錯誤，請稍後再試' });
}
