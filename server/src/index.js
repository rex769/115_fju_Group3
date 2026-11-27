import { createApp } from './app.js';
import { closePool, migrate } from './db.js';

const PORT = Number(process.env.PORT || 3000);

async function migrateWithRetry(attempts = 30) {
  for (let i = 1; ; i++) {
    try {
      await migrate();
      return;
    } catch (err) {
      if (i >= attempts) throw err;
      console.log(`waiting for database (${i}/${attempts}): ${err.code ?? err.message}`);
      await new Promise((r) => setTimeout(r, 2000));
    }
  }
}

await migrateWithRetry();
const server = createApp().listen(PORT, '0.0.0.0', () => {
  console.log(`鮮管家 API listening on :${PORT} (vision ${process.env.AI_API_KEY ? 'enabled' : 'disabled'})`);
});

const shutdown = () => {
  server.close(() => closePool().finally(() => process.exit(0)));
  setTimeout(() => process.exit(0), 5000).unref();
};
process.on('SIGTERM', shutdown);
process.on('SIGINT', shutdown);
