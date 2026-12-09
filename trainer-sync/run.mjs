import { openSync } from './server.mjs';
import { resolve } from 'node:path';

const path = process.env.MZFIT_SYNC_DB;
if (!path) throw Error('Set MZFIT_SYNC_DB to a private local SQLite file.');
const { server, createTrainer, closeDatabase } = openSync(resolve(path));
if (process.argv.includes('--new-trainer')) {
  console.log(createTrainer());
  closeDatabase();
} else {
  server.listen(8787, '127.0.0.1', () => {
    console.log('MzFit trainer sync prototype listening on http://127.0.0.1:8787');
  });
}
