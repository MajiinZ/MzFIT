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
  const reports = '/routines/' + assigned.body.id + '/completions';
  const first = { session: '44444444-0000-4000-8000-111111111111', finished: Date.now() - 1000 };
  assert.deepEqual((await call(route, trainer)).body, [{ title:'Gym day', latest:null, total:0 }]);
  assert.equal((await call(reports, beaLogin.body.token, first)).status, 404);
  assert.equal((await call(reports, trainer, first)).status, 401);
  assert.equal((await call(reports, adaLogin.body.token, { ...first, finished:0 })).status, 400);
  assert.equal((await call(reports, adaLogin.body.token, first)).status, 200);
  assert.equal((await call(reports, adaLogin.body.token, { ...first, finished:first.finished + 999 })).status, 200);
  assert.deepEqual((await call(route, trainer)).body, [{ title:'Gym day', latest:first.finished, total:1 }]);
  const next = { session:'44444444-0000-4000-8000-222222222222', finished:first.finished + 1 };
  assert.equal((await call(reports, adaLogin.body.token, next)).status, 200);
  assert.deepEqual((await call(route, trainer)).body, [{ title:'Gym day', latest:next.finished, total:2 }]);
  assert.equal((await call(route, other)).status, 404);
  assert.equal((await call(route, adaLogin.body.token)).status, 401);
  assert.equal(inbox.length,1);
  assert.equal(inbox[0].routine.routine.plan.title,'Gym day');
  assert.deepEqual(inbox[0].routine.routine.days,[]);

  const recapPath = '/clients/' + ada.id + '/recaps';
  assert.deepEqual((await call(recapPath, trainer)).body, []);
  const recapSession = '44444444-0000-4000-8000-333333333333';
  const recap = { note: 'The rack was taken.', exercises: [
    { name: 'Squat', sets: [{ reps: 8, weightKg: 35 }, { reps: 6 }] },
    { name: 'Plank', sets: [{ seconds: 30 }] },
  ] };
  const report = { session: recapSession, finished: Date.now(), recap };
  assert.equal((await call(reports, beaLogin.body.token, report)).status, 404);
  assert.equal((await call(reports, adaLogin.body.token, {
    ...report, recap: { ...recap, exercises: [{ name: 'Bad', sets: [{ reps: 5, weightKg: -1 }] }] },
  })).status, 400);
  assert.deepEqual((await call(recapPath, trainer)).body, []);
  assert.deepEqual((await call(reports, adaLogin.body.token, report)).body, { received: true, recapReceived: true });
  assert.equal((await call(reports, adaLogin.body.token, { ...report, recap: { ...recap, note: 'Duplicate' } })).status, 200);
  assert.deepEqual((await call(recapPath, trainer)).body, [{ title: 'Gym day', finished: report.finished, recap }]);
  assert.equal((await call(recapPath, other)).status, 404);
  assert.equal((await call(recapPath, adaLogin.body.token)).status, 401);
  assert.deepEqual((await call(route, trainer)).body, [{ title:'Gym day', latest:report.finished, total:3 }]);
});
