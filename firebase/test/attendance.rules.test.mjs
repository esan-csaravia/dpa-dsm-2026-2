// Emulator tests for the attendance (asistencias) Firestore rules.
// Run: npm run test:attendance   (from firebase/; starts the local emulator, no remote access).
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} from '@firebase/rules-unit-testing';
import {
  Timestamp,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  setDoc,
  writeBatch
} from 'firebase/firestore';

const A = 'academia-a';
const B = 'academia-b';
const SESSION = 'sess-1';      // belongs to equipo-1
const OTHER_SESSION = 'sess-2'; // belongs to equipo-2
const TEAM = 'equipo-1';
const OTHER_TEAM = 'equipo-2';

let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-sportpro',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') }
  });
});

after(async () => { await env.cleanup(); });

async function seedUser(db, uid, { rol, academy = A, estadoCuenta = 'ACTIVA', member = true, memberRol = rol, teams = [] }) {
  await setDoc(doc(db, `usuarios/${uid}`), { uid, rol, academiaId: academy, estadoRol: 'aprobado' });
  await setDoc(doc(db, `accesos/${uid}`), { estadoCuenta });
  if (member) {
    await setDoc(doc(db, `academias/${academy}/miembros/${uid}`), {
      rol: memberRol, estadoRol: 'APROBADO', activo: true, equipoIds: teams
    });
  }
}

async function seedAssignment(db, academy, team, uid) {
  await setDoc(doc(db, `academias/${academy}/equipos/${team}/asignacionesEntrenador/${uid}`), {
    estado: 'ACTIVA', entrenadorUid: uid
  });
}

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await seedUser(db, 'coach1', { rol: 'Entrenador' });
    await seedAssignment(db, A, TEAM, 'coach1');
    await seedUser(db, 'coachUnassigned', { rol: 'Entrenador' });
    await seedUser(db, 'coachOtherTeam', { rol: 'Entrenador' });
    await seedAssignment(db, A, OTHER_TEAM, 'coachOtherTeam');
    await seedUser(db, 'coachSuspended', { rol: 'Entrenador', estadoCuenta: 'SUSPENDIDA' });
    await seedAssignment(db, A, TEAM, 'coachSuspended');
    await seedUser(db, 'coachOtherAcademy', { rol: 'Entrenador', academy: B });
    await seedAssignment(db, B, TEAM, 'coachOtherAcademy');
    await seedUser(db, 'admin1', { rol: 'Administrador' });
    await seedUser(db, 'player1', { rol: 'Jugador', teams: [TEAM] });
    await seedUser(db, 'parent1', { rol: 'Padre de familia', teams: [TEAM] });
    await setDoc(doc(db, `academias/${A}/entrenamientos/${SESSION}`), { equipoId: TEAM, equipoNombre: 'Sub-12', fecha: '2026-12-05' });
    await setDoc(doc(db, `academias/${A}/entrenamientos/${OTHER_SESSION}`), { equipoId: OTHER_TEAM, equipoNombre: 'Sub-14', fecha: '2026-12-05' });
    await setDoc(doc(db, `academias/${B}/entrenamientos/${SESSION}`), { equipoId: TEAM, equipoNombre: 'Sub-12 B', fecha: '2026-12-05' });
    // Legacy attendance history that must stay readable.
    await setDoc(doc(db, `academias/${A}/entrenamientos/${SESSION}/asistencia/legacy1`), { estado: 'Presente', jugadorId: 'legacy1' });
  });
});

const as = (uid) => (uid ? env.authenticatedContext(uid).firestore() : env.unauthenticatedContext().firestore());

function payload(uid, i, { academy = A, team = TEAM, session = SESSION } = {}) {
  return {
    academiaId: academy,
    equipoId: team,
    entrenamientoId: session,
    jugadorId: `player-${i}`,
    membresiaId: `player-${i}`,
    nombre: `Jugador ${i}`,
    dorsal: String(i),
    estado: i % 3 === 0 ? 'Ausente' : i % 2 === 0 ? 'Tarde' : 'Presente',
    actualizadoPor: uid,
    actualizadoEn: Timestamp.now()
  };
}

// Mirrors the Android batch: one merge-set per player under asistencias + one merge-set on the session.
function attendanceBatch(db, uid, { count = 12, academy = A, session = SESSION, team = TEAM, mutate } = {}) {
  const batch = writeBatch(db);
  for (let i = 1; i <= count; i++) {
    let data = payload(uid, i, { academy, team, session });
    if (mutate) data = mutate(i, data) ?? data;
    batch.set(doc(db, `academias/${academy}/entrenamientos/${session}/asistencias/player-${i}`), data, { merge: true });
  }
  batch.set(doc(db, `academias/${academy}/entrenamientos/${session}`), {
    asistenciaConfirmada: true,
    resumenAsistencia: { Presente: 4, Tarde: 4, Ausente: 4 },
    editadoPor: uid,
    editadoEn: Timestamp.now()
  }, { merge: true });
  return batch;
}

// ---- authorized writes -------------------------------------------------------------------

test('assigned coach can save the complete 12-player batch + parent session update', async () => {
  await assertSucceeds(attendanceBatch(as('coach1'), 'coach1').commit());
  await env.withSecurityRulesDisabled(async (ctx) => {
    const snap = await getDocs(collection(ctx.firestore(), `academias/${A}/entrenamientos/${SESSION}/asistencias`));
    if (snap.size !== 12) throw new Error(`expected 12 attendance docs, got ${snap.size}`);
    const session = await getDoc(doc(ctx.firestore(), `academias/${A}/entrenamientos/${SESSION}`));
    if (session.data().asistenciaConfirmada !== true) throw new Error('parent session not updated');
  });
});

test('saving again updates existing documents (update path)', async () => {
  await assertSucceeds(attendanceBatch(as('coach1'), 'coach1').commit());
  await assertSucceeds(attendanceBatch(as('coach1'), 'coach1', {
    mutate: (i, d) => ({ ...d, estado: 'Ausente' })
  }).commit());
});

test('batch limit: a 30-player roster still commits (no per-player document access)', async () => {
  await assertSucceeds(attendanceBatch(as('coach1'), 'coach1', { count: 30 }).commit());
});

test('active approved administrator can save (coach() error must not block admin)', async () => {
  await assertSucceeds(attendanceBatch(as('admin1'), 'admin1').commit());
});

// ---- unauthorized writes -----------------------------------------------------------------

for (const uid of ['coachUnassigned', 'coachOtherTeam', 'coachOtherAcademy', 'coachSuspended', 'player1', 'parent1']) {
  test(`denied: ${uid}`, async () => {
    await assertFails(attendanceBatch(as(uid), uid).commit());
  });
}

test('denied: unauthenticated user', async () => {
  await assertFails(attendanceBatch(as(null), 'anon').commit());
});

test('denied: coach assigned to team 1 on a session of team 2', async () => {
  await assertFails(attendanceBatch(as('coach1'), 'coach1', { session: OTHER_SESSION, team: OTHER_TEAM }).commit());
});

test('denied: coach of another academy targeting this academy even with own-academy payload', async () => {
  await assertFails(attendanceBatch(as('coachOtherAcademy'), 'coachOtherAcademy', { academy: A }).commit());
});

test('denied: session that does not exist', async () => {
  await assertFails(attendanceBatch(as('coach1'), 'coach1', { session: 'missing' }).commit());
});

test('denied: attendance cannot be deleted by the assigned coach', async () => {
  await assertSucceeds(attendanceBatch(as('coach1'), 'coach1').commit());
  await assertFails(deleteDoc(doc(as('coach1'), `academias/${A}/entrenamientos/${SESSION}/asistencias/player-1`)));
});

// ---- payload / identity validation -------------------------------------------------------

const badPayloads = {
  'invalid estado': (i, d) => (i === 5 ? { ...d, estado: 'Excusado' } : d),
  'jugadorId differs from document id': (i, d) => (i === 5 ? { ...d, jugadorId: 'someone-else' } : d),
  'membresiaId differs from document id': (i, d) => (i === 5 ? { ...d, membresiaId: 'someone-else' } : d),
  'equipoId differs from session team': (i, d) => (i === 5 ? { ...d, equipoId: OTHER_TEAM } : d),
  'academiaId differs from path': (i, d) => (i === 5 ? { ...d, academiaId: B } : d),
  'entrenamientoId differs from path': (i, d) => (i === 5 ? { ...d, entrenamientoId: 'other' } : d),
  'actualizadoPor is another user': (i, d) => (i === 5 ? { ...d, actualizadoPor: 'admin1' } : d),
  'unexpected extra field': (i, d) => (i === 5 ? { ...d, rol: 'Administrador' } : d),
  'missing required field': (i, d) => { if (i === 5) { const { dorsal, ...rest } = d; return rest; } return d; },
  'timestamp far in the past': (i, d) => (i === 5 ? { ...d, actualizadoEn: Timestamp.fromMillis(Date.now() - 48 * 3600 * 1000) } : d),
  'dorsal is not a string': (i, d) => (i === 5 ? { ...d, dorsal: 7 } : d),
  'empty name': (i, d) => (i === 5 ? { ...d, nombre: '' } : d)
};

for (const [name, mutate] of Object.entries(badPayloads)) {
  test(`denied and atomic: one invalid document (${name}) rejects the whole batch`, async () => {
    await assertFails(attendanceBatch(as('coach1'), 'coach1', { mutate }).commit());
    await env.withSecurityRulesDisabled(async (ctx) => {
      const snap = await getDocs(collection(ctx.firestore(), `academias/${A}/entrenamientos/${SESSION}/asistencias`));
      if (snap.size !== 0) throw new Error(`batch was not atomic: ${snap.size} docs written`);
    });
  });
}

test('denied: batch cannot move the session to another team and write attendance for it', async () => {
  const db = as('coach1');
  const batch = writeBatch(db);
  batch.set(doc(db, `academias/${A}/entrenamientos/${SESSION}`), { equipoId: OTHER_TEAM }, { merge: true });
  batch.set(doc(db, `academias/${A}/entrenamientos/${SESSION}/asistencias/player-1`), payload('coach1', 1, { team: OTHER_TEAM }));
  await assertFails(batch.commit());
});

// ---- legacy reads and unrelated rules preserved -------------------------------------------

test('legacy asistencia and canonical asistencias remain readable by signed-in users', async () => {
  await assertSucceeds(getDoc(doc(as('player1'), `academias/${A}/entrenamientos/${SESSION}/asistencia/legacy1`)));
  await assertSucceeds(getDocs(collection(as('parent1'), `academias/${A}/entrenamientos/${SESSION}/asistencias`)));
  await assertFails(getDocs(collection(as(null), `academias/${A}/entrenamientos/${SESSION}/asistencias`)));
});

test('legacy asistencia (singular) stays read-only for everyone', async () => {
  await assertFails(setDoc(doc(as('coach1'), `academias/${A}/entrenamientos/${SESSION}/asistencia/p1`), { estado: 'Presente' }));
  await assertFails(setDoc(doc(as('admin1'), `academias/${A}/entrenamientos/${SESSION}/asistencia/p1`), { estado: 'Presente' }));
});

// ---- documents the known TECH-005 risk (existing permissive baseline, not introduced here) -

test('denied: a player cannot tamper with the parent session document (hardened)', async () => {
  await assertFails(setDoc(doc(as('player1'), `academias/${A}/entrenamientos/${SESSION}`), { objetivo: 'tampered' }, { merge: true }));
});
