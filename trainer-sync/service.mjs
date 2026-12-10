import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { Buffer } from 'node:buffer';

export const digest = token => createHash('sha256').update(token).digest('hex');
export const newToken = () => randomBytes(32).toString('base64url');
const inviteLifetime = 7 * 24 * 60 * 60 * 1000;
const json = (status, body, headers = {}) => Response.json(body, {
  status,
  headers: { 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff', ...headers },
});

class RequestError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

function validateRecap(recap) {
  const invalid = () => new RequestError(400, 'Invalid workout recap.');
  if (typeof recap?.note !== 'string' || recap.note.length > 500 ||
      !Array.isArray(recap.exercises) || recap.exercises.length < 1 || recap.exercises.length > 30) throw invalid();
  let count = 0;
  const exercises = recap.exercises.map(exercise => {
    if (typeof exercise?.name !== 'string' || !exercise.name.trim() || exercise.name.length > 120 ||
        !Array.isArray(exercise.sets) || exercise.sets.length < 1 || exercise.sets.length > 100) throw invalid();
    count += exercise.sets.length;
    if (count > 500) throw invalid();
    const sets = exercise.sets.map(set => {
      if (Number.isInteger(set?.seconds) && set.seconds >= 1 && set.seconds <= 86400 &&
          set.reps === undefined && set.weightKg === undefined) return { seconds: set.seconds };
      if (!Number.isInteger(set?.reps) || set.reps < 1 || set.reps > 999 || set.seconds !== undefined ||
          (set.weightKg !== undefined && (!Number.isFinite(set.weightKg) || set.weightKg < 0 || set.weightKg > 2000))) throw invalid();
      return set.weightKg === undefined ? { reps: set.reps } : { reps: set.reps, weightKg: set.weightKg };
    });
    return { name: exercise.name.trim(), sets };
  });
  return { note: recap.note.trim(), exercises };
}

export function createSync(db, hostedAccounts = null) {
  const transaction = db.transaction ?? (action => {
    db.exec('BEGIN');
    try {
      action();
      db.exec('COMMIT');
    } catch (error) {
      db.exec('ROLLBACK');
      throw error;
    }
  });
  db.exec(`
    CREATE TABLE IF NOT EXISTS trainers (id TEXT PRIMARY KEY, secret TEXT UNIQUE NOT NULL);
    CREATE TABLE IF NOT EXISTS clients (
      id TEXT PRIMARY KEY, trainer TEXT NOT NULL REFERENCES trainers(id),
      name TEXT NOT NULL, secret TEXT UNIQUE
    );
    CREATE TABLE IF NOT EXISTS invitations (
      secret TEXT PRIMARY KEY, client TEXT NOT NULL REFERENCES clients(id),
      expires INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS routines (
      id TEXT PRIMARY KEY, client TEXT NOT NULL REFERENCES clients(id),
      body TEXT NOT NULL, created INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS completions (
      assignment TEXT NOT NULL REFERENCES routines(id), session TEXT NOT NULL,
      finished INTEGER NOT NULL, PRIMARY KEY(assignment, session)
    );
    CREATE TABLE IF NOT EXISTS completion_recaps (
      assignment TEXT NOT NULL, session TEXT NOT NULL, document TEXT NOT NULL,
      PRIMARY KEY(assignment, session),
      FOREIGN KEY(assignment, session) REFERENCES completions(assignment, session) ON DELETE CASCADE
    );
    CREATE INDEX IF NOT EXISTS clients_by_trainer ON clients(trainer);
    CREATE INDEX IF NOT EXISTS invites_by_client ON invitations(client);
    CREATE INDEX IF NOT EXISTS routines_by_client ON routines(client, created);
  `);

  function createTrainer() {
    const token = newToken();
    db.prepare('INSERT INTO trainers VALUES (?, ?)').run(randomUUID(), digest(token));
    return token;
  }

  function requireActor(table, req) {
    const match = /^Bearer ([\w-]{43})$/.exec(req.headers.get('authorization') ?? '');
    if (!match) throw new RequestError(401, 'Access token required.');
    const secret = digest(match[1]);
    if (table === 'trainers' && hostedAccounts) {
      const id = hostedAccounts[secret];
      if (!id) throw new RequestError(401, 'Access token required.');
      if (!db.prepare('SELECT id FROM trainers WHERE id = ?').get(id)) {
        db.prepare('INSERT INTO trainers VALUES (?, ?)').run(id, secret);
      }
      return id;
    }
    const actor = db.prepare(`SELECT id FROM ${table} WHERE secret = ?`).get(secret);
    if (!actor) throw new RequestError(401, 'Access token required.');
    return actor.id;
  }

  async function readBody(req) {
    const chunks = [];
    let length = 0;
    if (req.headers.get('content-type')?.split(';')[0] !== 'application/json' || !req.body) {
      throw new RequestError(400, 'A JSON request is required.');
    }
    for await (const chunk of req.body) {
      length += chunk.length;
      if (length > 256 * 1024) throw new RequestError(413, 'Request is too large.');
      chunks.push(chunk);
    }
    try { return JSON.parse(Buffer.concat(chunks).toString('utf8')); }
    catch { throw new RequestError(400, 'A JSON request is required.'); }
  }

  function validateRoutine(file) {
    const plan = file?.routine?.plan;
    const text = (value, limit) => typeof value === 'string' && value.trim() && value.length <= limit;
    if (file?.format !== 'mzfit-routine-1' || file?.routine?.version !== 1 ||
        !text(plan?.id, 120) || !text(plan.title, 80) || !text(plan.bodyPart, 80) ||
        !Number.isInteger(plan.minutes) || plan.minutes < 1 || plan.minutes > 240 ||
        !Array.isArray(plan.exercises) || plan.exercises.length < 1 || plan.exercises.length > 30 ||
        !plan.exercises.every(item => text(item?.id, 120) && text(item.name, 120) &&
          text(item.reps, 90) && Number.isInteger(item.sets) && item.sets >= 1 && item.sets <= 20) ||
        plan.exercises.reduce((sets, item) => sets + item.sets, 0) > 500 ||
        new Set(plan.exercises.map(item => item.id)).size !== plan.exercises.length ||
        new Set(plan.exercises.map(item => item.name.trim().toLowerCase().replace(/\s+/g,' '))).size !== plan.exercises.length ||
        !text(plan.category, 80) || typeof plan.description !== 'string' || plan.description.length > 2000) {
      throw new RequestError(400, 'Invalid MzFit routine.');
    }
    return {
      format: file.format,
      routine: { version: 1, days: [], plan: {
        id: plan.id, title: plan.title, category: plan.category, minutes: plan.minutes,
        description: plan.description, bodyPart: plan.bodyPart,
        exercises: plan.exercises.map(({ id, name, sets, reps }) => ({ id, name, sets, reps })),
      } },
    };
  }

  async function handle(req) {
    try {
      const path = new URL(req.url).pathname;
      if (req.method === 'GET' && path === '/health') return json(200, { status: 'ok' });
      if (req.method === 'POST' && path === '/clients') {
        const trainer = requireActor('trainers', req);
        const body = await readBody(req);
        const name = typeof body?.name === 'string' ? body.name.trim() : '';
        if (!name || name.length > 80) throw new RequestError(400, 'Enter a client name or nickname.');
        const id = randomUUID();
        const invite = newToken();
        transaction(() => {
          db.prepare('INSERT INTO clients (id, trainer, name) VALUES (?, ?, ?)').run(id, trainer, name);
          db.prepare('INSERT INTO invitations VALUES (?, ?, ?)').run(digest(invite), id, Date.now() + inviteLifetime);
        });
        return json(201, { id, invite });
      }
      if (req.method === 'GET' && path === '/clients') {
        const trainer = requireActor('trainers', req);
        return json(200, db.prepare('SELECT id, name FROM clients WHERE trainer = ? ORDER BY name').all(trainer));
      }
      const replacement = /^\/clients\/([a-f0-9-]{36})\/invite$/.exec(path);
      if (req.method === 'POST' && replacement) {
        const trainer = requireActor('trainers', req);
        const client = db.prepare('SELECT id FROM clients WHERE id = ? AND trainer = ?').get(replacement[1], trainer);
        if (!client) throw new RequestError(404, 'Client unavailable.');
        const invite = newToken();
        transaction(() => {
          db.prepare('DELETE FROM invitations WHERE client = ?').run(client.id);
          db.prepare('INSERT INTO invitations VALUES (?, ?, ?)').run(digest(invite), client.id, Date.now() + inviteLifetime);
        });
        return json(201, { invite });
      }
      if (req.method === 'POST' && path === '/invitations/accept') {
        const { invite } = (await readBody(req)) ?? {};
        if (typeof invite !== 'string' || !/^[\w-]{43}$/.test(invite)) {
          throw new RequestError(404, 'Invitation unavailable.');
        }
        const hashed = digest(invite);
        const client = db.prepare('SELECT client FROM invitations WHERE secret = ? AND expires > ?').get(hashed, Date.now());
        if (!client) throw new RequestError(404, 'Invitation unavailable.');
        const token = newToken();
        transaction(() => {
          db.prepare('DELETE FROM invitations WHERE secret = ?').run(hashed);
          db.prepare('UPDATE clients SET secret = ? WHERE id = ?').run(digest(token), client.client);
        });
        return json(200, { token });
      }
      const assignment = /^\/clients\/([a-f0-9-]{36})\/routines$/.exec(path);
      if (req.method === 'POST' && assignment) {
        const trainer = requireActor('trainers', req);
        const client = db.prepare('SELECT id FROM clients WHERE id = ? AND trainer = ?').get(assignment[1], trainer);
        if (!client) throw new RequestError(404, 'Client unavailable.');
        const file = validateRoutine(await readBody(req));
        const body = JSON.stringify(file);
        const existing = db.prepare('SELECT id FROM routines WHERE client = ? AND body = ?').get(client.id, body);
        if (existing) return json(200, { id: existing.id });
        const id = randomUUID();
        db.prepare('INSERT INTO routines VALUES (?, ?, ?, ?)').run(id, client.id, body, Date.now());
        return json(201, { id });
      }
      const completion = /^\/routines\/([a-f0-9-]{36})\/completions$/.exec(path);
      if (req.method === 'POST' && completion) {
        const client = requireActor('clients', req);
        const id = completion[1];
        if (!db.prepare('SELECT id FROM routines WHERE id = ? AND client = ?').get(id, client)) {
          throw new RequestError(404, 'Assignment unavailable.');
        }
        const { session, finished, recap } = await readBody(req) ?? {};
        if (typeof session !== 'string' || !/^[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}$/.test(session) ||
            !Number.isSafeInteger(finished) || finished <= 0 || finished > 8640000000000000) {
          throw new RequestError(400, 'Invalid workout completion.');
        }
        const document = recap === undefined ? null : JSON.stringify(validateRecap(recap));
        transaction(() => {
          db.prepare('INSERT INTO completions (assignment, session, finished) VALUES (?, ?, ?) ON CONFLICT DO NOTHING')
            .run(id, session, finished);
          if (document !== null) db.prepare('INSERT INTO completion_recaps VALUES (?, ?, ?) ON CONFLICT DO NOTHING')
            .run(id, session, document);
        });
        return json(200, document === null ? { received: true } : { received: true, recapReceived: true });
      }
      const recaps = /^\/clients\/([a-f0-9-]{36})\/recaps$/.exec(path);
      if (req.method === 'GET' && recaps) {
        const trainer = requireActor('trainers', req);
        if (!db.prepare('SELECT id FROM clients WHERE id = ? AND trainer = ?').get(recaps[1], trainer)) {
          throw new RequestError(404, 'Client unavailable.');
        }
        const rows = db.prepare(`SELECT json_extract(r.body, '$.routine.plan.title') AS title, c.finished, cr.document
          FROM routines r JOIN completions c ON c.assignment = r.id
          JOIN completion_recaps cr ON cr.assignment = c.assignment AND cr.session = c.session
          WHERE r.client = ? ORDER BY c.finished DESC, c.session LIMIT 5`).all(recaps[1]);
        return json(200, rows.map(({ title, finished, document }) => ({ title, finished, recap: JSON.parse(document) })));
      }
      if (req.method === 'GET' && assignment) {
        const trainer = requireActor('trainers', req);
        if (!db.prepare('SELECT id FROM clients WHERE id = ? AND trainer = ?').get(assignment[1], trainer)) {
          throw new RequestError(404, 'Client unavailable.');
        }
        const rows = db.prepare(`SELECT json_extract(r.body, '$.routine.plan.title') AS title,
          MAX(c.finished) AS latest, COUNT(c.session) AS total FROM routines r
          LEFT JOIN completions c ON c.assignment = r.id WHERE r.client = ?
          GROUP BY r.id ORDER BY latest DESC, r.created DESC, r.id`).all(assignment[1]);
        return json(200, rows);
      }
      if (req.method === 'GET' && path === '/routines') {
        const client = requireActor('clients', req);
        return json(200, db.prepare('SELECT id, body, created FROM routines WHERE client = ? ORDER BY created DESC, id').all(client)
          .map(({ id, body, created }) => ({ id, routine: JSON.parse(body), created })), { 'X-MzFit-Workout-Recaps': '1' });
      }
      return json(404, { error: 'Route unavailable.' });
    } catch (error) {
      return json(error.status ?? 500, { error: error.status ? error.message : 'Unable to complete the request.' });
    }
  }
  return { handle, createTrainer };
}
