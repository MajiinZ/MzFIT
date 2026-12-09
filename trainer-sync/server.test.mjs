import test from 'node:test';
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { openSync } from './server.mjs';

test('a trainer can assign a routine and only the invited client can retrieve it', async t => {
  const { server, createTrainer, closeDatabase } = openSync(':memory:');
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(async () => { server.close(); await once(server,'close'); closeDatabase(); });
  const base = 'http://127.0.0.1:' + server.address().port;
  async function call(path, token, payload) {
    const response = await fetch(base + path, {
      method: payload === undefined ? 'GET' : 'POST',
      headers: { ...(token ? { authorization: 'Bearer ' + token } : {}), 'content-type':'application/json' },
      body: payload === undefined ? undefined : JSON.stringify(payload),
    });
    return { status: response.status, body: await response.json() };
  }
  const trainer = createTrainer();
  const other = createTrainer();
  const ada = (await call('/clients', trainer, { name: 'Ada' })).body;
  const bea = (await call('/clients', trainer, { name: 'Bea' })).body;
  assert.deepEqual((await call('/clients', other)).body, []);
  const routine = { format:'mzfit-routine-1', routine:{ version:1, days:[1], plan:{
    id:'p', title:'Gym day', category:'Strength', minutes:30, description:'', bodyPart:'Full body',
    exercises:[{ id:'e', name:'Squat', sets:3, reps:'8' }],
  } } };
  const route = '/clients/' + ada.id + '/routines';
  const inviteRoute = '/clients/' + ada.id + '/invite';
  assert.equal((await call(inviteRoute, other, {})).status,404);
  const replacement = await call(inviteRoute, trainer, {});
  assert.equal(replacement.status,201);
  assert.equal((await call(route, other, routine)).status,404);
  assert.equal((await call(route, trainer, {})).status,400);
  const assigned = await call(route, trainer, routine);
  assert.equal(assigned.status,201);
  assert.deepEqual(await call(route, trainer, routine), { status:200, body:assigned.body });
  assert.equal((await call('/invitations/accept',null,{ invite:ada.invite })).status,404);
  const adaLogin = await call('/invitations/accept', null, { invite: replacement.body.invite });
  const beaLogin = await call('/invitations/accept', null, { invite: bea.invite });
  assert.equal(adaLogin.status,200);
  assert.equal((await call('/invitations/accept',null,{ invite:replacement.body.invite })).status,404);
  assert.equal((await call('/routines')).status,401);
  assert.equal((await call('/routines',trainer)).status,401);
  assert.equal((await call('/clients',adaLogin.body.token)).status,401);
  assert.deepEqual((await call('/routines',beaLogin.body.token)).body,[]);
  const inbox = (await call('/routines',adaLogin.body.token)).body;
  assert.equal(inbox.length,1);
  assert.equal(inbox[0].routine.routine.plan.title,'Gym day');
  assert.deepEqual(inbox[0].routine.routine.days,[]);
});
