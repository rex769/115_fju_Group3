import express from 'express';
import { query } from './db.js';
import { HttpError, errorHandler } from './errors.js';
import { requireAuth, requireMember } from './auth.js';
import authRoutes from './routes/auth.js';
import { publicRouter as householdPublic, memberRouter as householdMember } from './routes/households.js';
import foodRoutes from './routes/foods.js';
import historyRoutes from './routes/history.js';
import shoppingRoutes from './routes/shopping.js';
import syncRoutes from './routes/sync.js';
import safetyRoutes from './routes/safety.js';
import healthRoutes from './routes/health.js';
import barcodeRoutes from './routes/barcode.js';
import visionRoutes from './routes/vision.js';

export function createApp() {
  const app = express();
  app.disable('x-powered-by');

  // 簡易存取紀錄：只記方法、路徑、狀態碼、耗時（不記內容、權杖、查詢字串）
  if (process.env.NODE_ENV !== 'test') {
    app.use((req, res, next) => {
      const start = process.hrtime.bigint();
      res.on('finish', () => {
        const ms = Number(process.hrtime.bigint() - start) / 1e6;
        console.log(`${req.method} ${req.path} ${res.statusCode} ${ms.toFixed(0)}ms`);
      });
      next();
    });
  }

  app.use(express.json({ limit: '8mb' }));

  const api = express.Router();

  api.get('/health', (req, res) => res.json({ ok: true }));
  api.use(authRoutes); // /auth/*（register/login 不需登入）、/me

  api.use(requireAuth); // 以下全部需要登入

  api.get('/recipes', async (req, res) => {
    const { rows } = await query('SELECT id, title, description, category, minutes, ingredients, steps, tags FROM recipes ORDER BY id');
    res.json({ items: rows });
  });
  api.use(healthRoutes); // /health/catalog、/me/health…、/users/:uid/health
  api.use(barcodeRoutes);
  api.use(visionRoutes);

  api.use(householdPublic); // POST /households、POST /households/join（必須在 :hid 之前）

  const household = express.Router({ mergeParams: true });
  household.use(householdMember);
  household.use('/foods', foodRoutes);
  household.use('/shopping', shoppingRoutes);
  household.use(historyRoutes);
  household.use(syncRoutes);
  household.use(safetyRoutes);
  api.use('/households/:hid', requireMember, household);

  api.use((req, res, next) => next(new HttpError(404, 'not_found', '找不到這個 API')));

  app.use('/api', api);
  app.use((req, res, next) => next(new HttpError(404, 'not_found', '找不到這個 API')));
  app.use(errorHandler);
  return app;
}
