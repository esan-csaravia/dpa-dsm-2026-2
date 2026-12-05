// Emulator security-regression tests for the authorization data the attendance rules rely on
// (usuarios, accesos, miembros, asignacionesEntrenador, entrenamientos, membresiasEquipo).
// Run: npm run test:attendance   (local emulator only, project demo-sportpro).
//
// Tests whose name starts with "KNOWN LIMITATION" assert a behaviour that is STILL INSECURE.
// They pass when the weakness is reproduced and are NOT security passes.
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { Timestamp, deleteDoc, doc, setDoc, updateDoc, writeBatch } from 'firebase/firestore';

const A = 'academia-a';
const DEMO = 'academia-demo'; // FirebaseMatchManager.DEMO_ACADEMY_ID
const TEAM = 'equipo-1';
const OTHER_TEAM = 'equipo-2';
const SESSION = 'sess-1';

let env;
before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-sportpro',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') }
  });
});
after(async () => { await env.cleanup(); });

async function seedUser(db, uid, { rol, academy = A, estadoCuenta = 'ACTIVA', memberState = 'APROBADO', member = true }) {
  await setDoc(doc(db, `usuarios/${uid}`), { uid, rol, academiaId: academy, estadoRol: 'aprobado', nombre: uid });
  await setDoc(doc(db, `accesos/${uid}`), { estadoCuenta });
  if (member) {
    await setDoc(doc(db, `academias/${academy}/miembros/${uid}`), {
      rol, estadoRol: memberState, activo: memberState === 'APROBADO', equipoIds: []
    });
  }
}
const assign = (db, academy, team, uid, estado = 'ACTIVA') =>
  setDoc(doc(db, `academias/${academy}/equipos/${team}/asignacionesEntrenador/${uid}`), { estado, entrenadorUid: uid });

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await seedUser(db, 'coach1', { rol: 'Entrenador' });
    await assign(db, A, TEAM, 'coach1');
    await seedUser(db, 'coachOther', { rol: 'Entrenador' });
    await assign(db, A, OTHER_TEAM, 'coachOther');
    await seedUser(db, 'coachFree', { rol: 'Entrenador' });                       // approved, unassigned
    await seedUser(db, 'coachPending', { rol: 'Entrenador', memberState: 'PENDIENTE' });
    await seedUser(db, 'admin1', { rol: 'Administrador' });
    await seedUser(db, 'adminDemo', { rol: 'Administrador', academy: DEMO });
    await seedUser(db, 'pendingDemo', { rol: 'Entrenador', academy: DEMO, memberState: 'PENDIENTE' });
    await seedUser(db, 'player1', { rol: 'Jugador', member: false });
    await seedUser(db, 'parent1', { rol: 'Padre de familia', member: false });
    await setDoc(doc(db, `academias/${A}/equipos/${TEAM}`), { estado: 'ACTIVO', entrenadorPrincipalUid: 'coach1' });
    await setDoc(doc(db, `academias/${A}/equipos/${OTHER_TEAM}`), { estado: 'ACTIVO' });
    await setDoc(doc(db, `academias/${A}/entrenamientos/${SESSION}`), { equipoId: TEAM, fecha: '2026-12-05' });
    await setDoc(doc(db, `academias/${A}/entrenamientos/confirmed`), { equipoId: TEAM, asistenciaConfirmada: true });
    await setDoc(doc(db, `academias/${A}/equipos/${TEAM}/membresiasEquipo/player1`), { jugadorUid: 'player1', jugadorId: 'player1', estado: 'ACTIVA' });
  });
});

const as = (uid, claims) => (uid ? env.authenticatedContext(uid, claims).firestore() : env.unauthenticatedContext().firestore());
const now = () => Timestamp.now();

// ---- registration workflows (payloads copied from AuthRepository.registerUser) ------------

function profile(uid, rol, estadoRol, email) {
  return { uid, nombre: 'N', apellidos: 'A', email, rol, estadoRol, academiaId: DEMO };
}

for (const [rol, estadoRol] of [['Jugador', 'aprobado'], ['Padre de familia', 'aprobado'], ['Entrenador', 'pendiente'], ['Administrador', 'pendiente']]) {
  test(`registration still works: ${rol}`, async () => {
    const uid = `new-${estadoRol}-${rol.length}`;
    const db = as(uid, { email: `${uid}@x.com` });
    await assertSucceeds(setDoc(doc(db, `usuarios/${uid}`), profile(uid, rol, estadoRol, `${uid}@x.com`)));
    await assertSucceeds(setDoc(doc(db, `accesos/${uid}`), { estadoCuenta: 'ACTIVA' }));
    if (rol === 'Entrenador' || rol === 'Administrador') {
      await assertSucceeds(setDoc(doc(db, `academias/${DEMO}/miembros/${uid}`), {
        rol, estadoRol: 'PENDIENTE', activo: false, equipoIds: []
      }));
    }
  });
}

test('login fallback still works: accesos created for a Jugador with no accesos document', async () => {
  const db = as('orphan', { email: 'o@x.com' });
  await assertSucceeds(setDoc(doc(db, 'accesos/orphan'), { estadoCuenta: 'ACTIVA' }));
});

// ---- unauthorized access / role document changes ------------------------------------------

test('denied: self-registration as an already-approved Administrator profile', async () => {
  const db = as('evil', { email: 'e@x.com' });
  await assertFails(setDoc(doc(db, 'usuarios/evil'), profile('evil', 'Administrador', 'aprobado', 'e@x.com')));
});

test('denied: creating a profile for another uid', async () => {
  await assertFails(setDoc(doc(as('evil', { email: 'e@x.com' }), 'usuarios/victim'), profile('victim', 'Jugador', 'aprobado', 'e@x.com')));
});

for (const [name, patch] of [['rol', { rol: 'Administrador' }], ['estadoRol', { estadoRol: 'APROBADO' }], ['academiaId', { academiaId: 'academia-b' }]]) {
  test(`denied: owner changes own protected profile field ${name}`, async () => {
    await assertFails(updateDoc(doc(as('coachPending'), 'usuarios/coachPending'), patch));
  });
}

test('allowed: owner edits a non-privileged profile field', async () => {
  await assertSucceeds(updateDoc(doc(as('player1'), 'usuarios/player1'), { nombre: 'Nuevo' }));
});

test('denied: assigned coach changes another user\'s role', async () => {
  await assertFails(updateDoc(doc(as('coach1'), 'usuarios/player1'), { rol: 'Administrador' }));
});

test('denied: self-creating accesos in a non-ACTIVA / extended shape or for another uid', async () => {
  const db = as('fresh');
  await assertFails(setDoc(doc(db, 'accesos/fresh'), { estadoCuenta: 'ADMIN' }));
  await assertFails(setDoc(doc(db, 'accesos/fresh'), { estadoCuenta: 'ACTIVA', rol: 'Administrador' }));
  await assertFails(setDoc(doc(db, 'accesos/someoneElse'), { estadoCuenta: 'ACTIVA' }));
});

test('denied: a suspended user reactivates their own accesos', async () => {
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), 'accesos/player1'), { estadoCuenta: 'SUSPENDIDA' }));
  await assertFails(setDoc(doc(as('player1'), 'accesos/player1'), { estadoCuenta: 'ACTIVA' }));
});

test('denied: non-admins (coach, unauthenticated) change or delete accesos', async () => {
  await assertFails(setDoc(doc(as('coach1'), 'accesos/player1'), { estadoCuenta: 'SUSPENDIDA' }));
  await assertFails(deleteDoc(doc(as('coach1'), 'accesos/player1')));
  await assertFails(setDoc(doc(as(null), 'accesos/player1'), { estadoCuenta: 'SUSPENDIDA' }));
});

test('denied: self-created miembros that is approved / active / admin', async () => {
  const db = as('evil');
  await assertFails(setDoc(doc(db, `academias/${A}/miembros/evil`), { rol: 'Administrador', estadoRol: 'APROBADO', activo: true, equipoIds: [] }));
  await assertFails(setDoc(doc(db, `academias/${A}/miembros/evil`), { rol: 'Administrador', estadoRol: 'PENDIENTE', activo: true, equipoIds: [] }));
  await assertFails(setDoc(doc(db, `academias/${A}/miembros/evil`), { rol: 'Jugador', estadoRol: 'PENDIENTE', activo: false, equipoIds: [] }));
  await assertFails(setDoc(doc(db, `academias/${A}/miembros/victim`), { rol: 'Entrenador', estadoRol: 'PENDIENTE', activo: false, equipoIds: [] }));
});

test('denied: pending coach approves themself (miembros / accesos / usuarios batch)', async () => {
  const db = as('coachPending');
  const batch = writeBatch(db);
  batch.set(doc(db, `academias/${A}/miembros/coachPending`), { estadoRol: 'APROBADO', activo: true }, { merge: true });
  await assertFails(batch.commit());
});

test('denied: coach or player edits another member document', async () => {
  await assertFails(updateDoc(doc(as('coach1'), `academias/${A}/miembros/coachPending`), { estadoRol: 'APROBADO', activo: true }));
  await assertFails(deleteDoc(doc(as('player1'), `academias/${A}/miembros/admin1`)));
});

// ---- account approval workflow (CoachManagementRepository.approveCoach) --------------------

function approvalBatch(db, academy, coachUid) {
  const batch = writeBatch(db);
  batch.set(doc(db, `academias/${academy}/miembros/${coachUid}`),
    { rol: 'Entrenador', estadoRol: 'APROBADO', activo: true, equipoIds: ['los-cedros'] }, { merge: true });
  batch.set(doc(db, `usuarios/${coachUid}`), { rol: 'Entrenador', estadoRol: 'aprobado', academiaId: academy }, { merge: true });
  batch.set(doc(db, `accesos/${coachUid}`), { estadoCuenta: 'ACTIVA' }, { merge: true });
  batch.set(doc(db, `academias/${academy}/directorioEntrenadores/${coachUid}`), { nombre: 'C', apellidos: 'P' }, { merge: true });
  return batch;
}

test('valid: administrator approves a pending coach (4-document approval batch)', async () => {
  await assertSucceeds(approvalBatch(as('adminDemo'), DEMO, 'pendingDemo').commit());
});

test('denied: approval by a coach, a player, an unauthenticated user or the pending coach', async () => {
  for (const uid of ['coach1', 'player1', null, 'pendingDemo']) {
    await assertFails(approvalBatch(as(uid), DEMO, 'pendingDemo').commit());
  }
});

test('denied: administrator of another academy approves a coach of this academy', async () => {
  await assertFails(approvalBatch(as('admin1'), DEMO, 'pendingDemo').commit());
});

// ---- coach assignment workflow (CoachManagementRepository.changePrincipal) -----------------

function assignmentBatch(db, uid, team, coachUid, estado = 'ACTIVA') {
  const batch = writeBatch(db);
  batch.set(doc(db, `academias/${A}/equipos/${team}/asignacionesEntrenador/${coachUid}`), {
    entrenadorUid: coachUid, estado, principal: true, historialId: 'ev-1',
    editadoPor: uid, editadoEn: now(), creadoPor: uid, creadoEn: now()
  });
  batch.set(doc(db, `academias/${A}/equipos/${team}`), {
    entrenadorPrincipalUid: estado === 'ACTIVA' ? coachUid : null, editadoPor: uid, editadoEn: now()
  }, { merge: true });
  batch.set(doc(db, `academias/${A}/equipos/${team}/asignacionesEntrenador/${coachUid}/historial/ev-1`), {
    entrenadorUid: coachUid, estado, creadoPor: uid, creadoEn: now()
  });
  return batch;
}

test('valid: administrator assigns an approved coach to a team', async () => {
  await assertSucceeds(assignmentBatch(as('admin1'), 'admin1', OTHER_TEAM, 'coachFree').commit());
});

test('valid: administrator deactivates an assignment', async () => {
  await assertSucceeds(assignmentBatch(as('admin1'), 'admin1', TEAM, 'coach1', 'INACTIVA').commit());
});

test('denied: administrator activates a coach whose role is not approved', async () => {
  await assertFails(assignmentBatch(as('admin1'), 'admin1', TEAM, 'coachPending').commit());
});

test('denied: coaches, players and anonymous users change assignments', async () => {
  for (const uid of ['coach1', 'coachFree', 'player1', 'parent1', null]) {
    await assertFails(assignmentBatch(as(uid), uid ?? 'anon', OTHER_TEAM, uid ?? 'coachFree').commit());
  }
});

test('denied: assigned coach edits, extends or deletes own assignment', async () => {
  const path = `academias/${A}/equipos/${TEAM}/asignacionesEntrenador/coach1`;
  await assertFails(updateDoc(doc(as('coach1'), path), { principal: false }));
  await assertFails(deleteDoc(doc(as('coach1'), path)));
  await assertFails(setDoc(doc(as('coach1'), `academias/${A}/equipos/${OTHER_TEAM}/asignacionesEntrenador/coach1`), { estado: 'ACTIVA', entrenadorUid: 'coach1' }));
});

test('denied: assignment history is append-only (no update/delete, even for admins)', async () => {
  const path = `academias/${A}/equipos/${TEAM}/asignacionesEntrenador/coach1/historial/ev-1`;
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), path), { estado: 'ACTIVA' }));
  await assertFails(updateDoc(doc(as('admin1'), path), { estado: 'INACTIVA' }));
  await assertFails(deleteDoc(doc(as('admin1'), path)));
});

// ---- training sessions (parent document of attendance) ------------------------------------

const sessionPath = (id) => `academias/${A}/entrenamientos/${id}`;

test('valid: assigned coach creates and updates a session of their team; admin may too', async () => {
  await assertSucceeds(setDoc(doc(as('coach1'), sessionPath('new-1')), { equipoId: TEAM, objetivo: 'x', actualizadoPor: 'coach1' }));
  await assertSucceeds(setDoc(doc(as('coach1'), sessionPath('new-1')), { equipoId: TEAM, objetivo: 'y', actualizadoPor: 'coach1' }));
  await assertSucceeds(setDoc(doc(as('admin1'), sessionPath('new-2')), { equipoId: OTHER_TEAM, objetivo: 'z' }));
});

test('denied: players, parents, anonymous and unassigned coaches write sessions', async () => {
  for (const uid of ['player1', 'parent1', null, 'coachFree', 'coachOther']) {
    await assertFails(setDoc(doc(as(uid), sessionPath(SESSION)), { objetivo: 'tampered' }, { merge: true }));
    await assertFails(setDoc(doc(as(uid), sessionPath('forged')), { equipoId: TEAM }));
  }
});

test('denied: coach creates a session for a team they are not assigned to', async () => {
  await assertFails(setDoc(doc(as('coach1'), sessionPath('x')), { equipoId: OTHER_TEAM }));
});

test('denied: coach moves a session to a team they do not manage', async () => {
  await assertFails(updateDoc(doc(as('coach1'), sessionPath(SESSION)), { equipoId: OTHER_TEAM }));
});

test('valid before attendance / denied after: administrator changes the session team', async () => {
  await assertSucceeds(updateDoc(doc(as('admin1'), sessionPath(SESSION)), { equipoId: OTHER_TEAM }));
  await assertFails(updateDoc(doc(as('admin1'), sessionPath('confirmed')), { equipoId: OTHER_TEAM }));
});

test('denied: team change combined with an attendance write in one batch', async () => {
  const db = as('admin1');
  const batch = writeBatch(db);
  batch.update(doc(db, sessionPath('confirmed')), { equipoId: OTHER_TEAM });
  batch.set(doc(db, `${sessionPath('confirmed')}/asistencias/p1`), {
    academiaId: A, equipoId: OTHER_TEAM, entrenamientoId: 'confirmed', jugadorId: 'p1', membresiaId: 'p1',
    nombre: 'P', dorsal: '1', estado: 'Presente', actualizadoPor: 'admin1', actualizadoEn: now()
  });
  await assertFails(batch.commit());
});

test('valid / denied: only coach or admin delete sessions', async () => {
  await assertFails(deleteDoc(doc(as('player1'), sessionPath(SESSION))));
  await assertSucceeds(deleteDoc(doc(as('coach1'), sessionPath(SESSION))));
});

// ---- roster memberships --------------------------------------------------------------------

const membership = (team, id) => `academias/${A}/equipos/${team}/membresiasEquipo/${id}`;
const membershipData = { jugadorUid: 'player2', jugadorId: 'player2', nombreDeportivo: 'P2', estado: 'ACTIVA', creadoPor: 'x' };

test('valid: assigned coach and admin incorporate / unlink players', async () => {
  await assertSucceeds(setDoc(doc(as('coach1'), membership(TEAM, 'player2')), membershipData, { merge: true }));
  await assertSucceeds(updateDoc(doc(as('admin1'), membership(TEAM, 'player1')), { estado: 'DESVINCULADO' }));
});

test('denied: players, parents, anonymous and other-team coaches change memberships', async () => {
  for (const uid of ['player1', 'parent1', null, 'coachOther', 'coachFree']) {
    await assertFails(setDoc(doc(as(uid), membership(TEAM, 'player2')), membershipData, { merge: true }));
  }
  await assertFails(updateDoc(doc(as('player1'), membership(TEAM, 'player1')), { estado: 'DESVINCULADO' }));
  await assertFails(deleteDoc(doc(as('player1'), membership(TEAM, 'player1'))));
});

// ---- limitations that remain (NOT security passes) ------------------------------------------

test('KNOWN LIMITATION (not a PASS): attendance can name a player with no membership', async () => {
  // Verifying membership per player needs one document access per player (batch limit 20),
  // so the rules only bind attendance to a coach/admin of the session team.
  const db = as('coach1');
  await assertSucceeds(setDoc(doc(db, `${sessionPath(SESSION)}/asistencias/ghost-player`), {
    academiaId: A, equipoId: TEAM, entrenamientoId: SESSION, jugadorId: 'ghost-player', membresiaId: 'ghost-player',
    nombre: 'Ghost', dorsal: '99', estado: 'Presente', actualizadoPor: 'coach1', actualizadoEn: now()
  }));
});

test('KNOWN LIMITATION (not a PASS): any signed-in user can still forge team documents (equipos update)', async () => {
  await assertSucceeds(updateDoc(doc(as('player1'), `academias/${A}/equipos/${TEAM}`), { entrenadorPrincipalUid: 'player1' }));
});
