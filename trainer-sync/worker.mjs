import { DurableObject } from 'cloudflare:workers';
import { createSync } from './service.mjs';

export class TrainerSync extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    const sql = ctx.storage.sql;
    const accounts = Object.assign(Object.create(null), env.TRAINER_ACCOUNTS);
    this.sync = createSync({
      exec: statement => sql.exec(statement),
      prepare: statement => ({
        get: (...parameters) => sql.exec(statement, ...parameters).toArray()[0],
        all: (...parameters) => sql.exec(statement, ...parameters).toArray(),
        run: (...parameters) => sql.exec(statement, ...parameters),
      }),
      transaction: action => ctx.storage.transactionSync(action),
    }, accounts);
  }

  fetch(request) {
    return this.sync.handle(request);
  }
}

export default {
  fetch(request, env) {
    if (new URL(request.url).protocol !== 'https:') return new Response(null, { status: 400 });
    return env.SYNC.getByName('trainer-sync').fetch(request);
  },
};
