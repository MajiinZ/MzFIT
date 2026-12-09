import { createServer } from 'node:http';
import { Readable } from 'node:stream';
import { DatabaseSync } from 'node:sqlite';
import { createSync } from './service.mjs';

export function openSync(databasePath) {
  const db = new DatabaseSync(databasePath);
  db.exec('PRAGMA foreign_keys = ON');
  const { handle, createTrainer } = createSync(db);
  const server = createServer({ requestTimeout: 15_000 }, async (req, res) => {
    try {
      const response = await handle(new Request(new URL(req.url, 'http://localhost'), {
        method: req.method,
        headers: req.headers,
        ...(req.method === 'GET' || req.method === 'HEAD' ? {} : { body: Readable.toWeb(req), duplex: 'half' }),
      }));
      res.writeHead(response.status, Object.fromEntries(response.headers));
      res.end(await response.text());
    } catch {
      res.writeHead(400);
      res.end();
    }
  });
  return { server, createTrainer, closeDatabase: () => db.close() };
}
