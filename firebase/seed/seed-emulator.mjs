// Idempotent seed for the LOCAL Firebase Emulator only (project demo-sportpro).
//   node seed/seed-emulator.mjs            create/overwrite the seeded users and documents
//   node seed/seed-emulator.mjs --reset    first wipe ALL emulator Auth users and Firestore data
// It only talks to 127.0.0.1 (Auth 9099, Firestore 8080); there is no remote code path.
// Firestore writes bypass security rules (owner token), exactly like a trusted backend would.
import { initializeApp } from 'firebase/app';
import {
  connectAuthEmulator, createUserWithEmailAndPassword, getAuth, signInWithEmailAndPassword, signOut
} from 'firebase/auth';
import { Timestamp, doc, setDoc } from 'firebase/firestore';
import { initializeTestEnvironment } from '@firebase/rules-unit-testing';

const PROJECT = 'demo-sportpro';
const HOST = '127.0.0.1';
const AUTH_PORT = 9099;
const FS_PORT = 8080;
const ACADEMY = 'academia-demo'; // FirebaseMatchManager.DEMO_ACADEMY_ID
export const PASSWORD = 'Sportpro-demo-1'; // emulator-only throwaway password
const DOMAIN = 'demo.sportpro';

const T1 = 'los-cedros';
const T2 = 'halcones';

const people = [
  { key: 'admin', rol: 'Administrador', nombre: 'Ada', apellidos: 'Admin' },
  { key: 'coach1', rol: 'Entrenador', nombre: 'Carlos', apellidos: 'Asignado' },
  { key: 'coach2', rol: 'Entrenador', nombre: 'Diana', apellidos: 'SinEquipo' },
  { key: 'coachpending', rol: 'Entrenador', nombre: 'Pablo', apellidos: 'Pendiente', pending: true },
  { key: 'player1', rol: 'Jugador', nombre: 'Jugador', apellidos: 'Uno', team: T1, dorsal: 1, posicion: 'Portero' },
  { key: 'player2', rol: 'Jugador', nombre: 'Jugador', apellidos: 'Dos', team: T1, dorsal: 7, posicion: 'Delantero' },
  { key: 'player3', rol: 'Jugador', nombre: 'Jugador', apellidos: 'Tres', team: T1, dorsal: 10, posicion: 'Mediocampista' },
  { key: 'player4', rol: 'Jugador', nombre: 'Jugador', apellidos: 'Cuatro', team: T2, dorsal: 5, posicion: 'Defensa' },
  { key: 'parent1', rol: 'Padre de familia', nombre: 'Patricia', apellidos: 'Apoderada' }
];

async function reset() {
  const a = await fetch(`http://${HOST}:${AUTH_PORT}/emulator/v1/projects/${PROJECT}/accounts`, { method: 'DELETE' });
  const f = await fetch(`http://${HOST}:${FS_PORT}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`, { method: 'DELETE' });
  if (!a.ok || !f.ok) throw new Error(`reset failed (auth ${a.status}, firestore ${f.status}). Is the emulator running?`);
  console.log('reset: emulator Auth users and Firestore data wiped');
}

async function ensureUser(auth, email) {
  try {
    return (await createUserWithEmailAndPassword(auth, email, PASSWORD)).user.uid;
  } catch (e) {
    if (e.code !== 'auth/email-already-in-use') throw e;
    return (await signInWithEmailAndPassword(auth, email, PASSWORD)).user.uid;
  }
}

async function main() {
  if (process.argv.includes('--reset')) await reset();

  const app = initializeApp({ projectId: PROJECT, apiKey: 'demo-fake-api-key-not-a-credential' });
  const auth = getAuth(app);
  connectAuthEmulator(auth, `http://${HOST}:${AUTH_PORT}`, { disableWarnings: true });

  const uid = {};
  for (const p of people) {
    p.email = `${p.key}@${DOMAIN}`;
    uid[p.key] = await ensureUser(auth, p.email);
    p.uid = uid[p.key];
  }
  await signOut(auth);

  const env = await initializeTestEnvironment({ projectId: PROJECT, firestore: { host: HOST, port: FS_PORT } });
  const now = Timestamp.now();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const set = (path, data) => setDoc(doc(db, path), data);
    const A = `academias/${ACADEMY}`;

    await set(A, { nombre: 'Academia Demo', estado: 'ACTIVA' });

    for (const p of people) {
      const approved = !p.pending;
      await set(`usuarios/${p.uid}`, {
        uid: p.uid, nombre: p.nombre, apellidos: p.apellidos, email: p.email, rol: p.rol,
        estadoRol: approved ? 'aprobado' : 'pendiente', academiaId: ACADEMY
      });
      await set(`accesos/${p.uid}`, { estadoCuenta: 'ACTIVA' });
      if (p.rol === 'Administrador' || p.rol === 'Entrenador') {
        await set(`${A}/miembros/${p.uid}`, {
          rol: p.rol, estadoRol: approved ? 'APROBADO' : 'PENDIENTE', activo: approved, equipoIds: []
        });
      }
      if (p.rol === 'Entrenador') {
        await set(`${A}/directorioEntrenadores/${p.uid}`, { nombre: p.nombre, apellidos: p.apellidos });
      }
      if (p.rol === 'Jugador') {
        await set(`${A}/directorioJugadoresDemo/${p.uid}`, { nombreDeportivo: `${p.nombre} ${p.apellidos}` });
        await set(`perfilesJugadores/${p.uid}`, { nombreDeportivo: `${p.nombre} ${p.apellidos}`, posicion: p.posicion, dorsal: p.dorsal });
      }
    }

    const teams = [
      { id: T1, nombre: 'Los Cedros', categoria: 'Sub-12', principal: uid.coach1, principalName: 'Carlos Asignado' },
      { id: T2, nombre: 'Halcones', categoria: 'Sub-14', principal: null, principalName: 'Sin DT asignado' }
    ];
    for (const t of teams) {
      await set(`${A}/equipos/${t.id}`, {
        nombre: t.nombre, categoria: t.categoria, division: 'A', temporada: '2026', estado: 'ACTIVO',
        entrenadorPrincipalUid: t.principal, entrenadorPrincipalNombre: t.principalName
      });
    }
    // coach1 is the active principal coach of Los Cedros; Halcones has no coach (admin assigns coach2 in E2E).
    await set(`${A}/equipos/${T1}/asignacionesEntrenador/${uid.coach1}`, {
      entrenadorUid: uid.coach1, estado: 'ACTIVA', principal: true, historialId: 'seed-1',
      desde: now, hasta: null, creadoPor: uid.admin, creadoEn: now
    });
    await set(`${A}/equipos/${T1}/asignacionesEntrenador/${uid.coach1}/historial/seed-1`, {
      entrenadorUid: uid.coach1, estado: 'ACTIVA', creadoPor: uid.admin, creadoEn: now
    });

    // Membership document id == player uid (the contract used by DemoRecruitmentRepository).
    for (const p of people.filter((x) => x.rol === 'Jugador')) {
      await set(`${A}/equipos/${p.team}/membresiasEquipo/${p.uid}`, {
        jugadorUid: p.uid, jugadorId: p.uid, nombreDeportivo: `${p.nombre} ${p.apellidos}`,
        dorsal: p.dorsal, posicion: p.posicion, estado: 'ACTIVA', desde: now, hasta: null, creadoPor: uid.admin, creadoEn: now
      });
      await set(`${A}/reservasJugadorDemo/${p.uid}`, { equipoId: p.team, creadoEn: now });
    }

    await set(`vinculosApoderado/${uid.parent1}/jugadores/${uid.player1}`, {
      jugadorUid: uid.player1, estado: 'ACTIVO', creadoEn: now, creadoPor: uid.admin,
      privacidad: { verPerfil: true, verMensualidades: true, verEstadisticas: true }
    });

    const session = (id, team, teamName, fecha, hora, objetivo) =>
      set(`${A}/entrenamientos/${id}`, {
        fecha, hora, equipoId: team, equipoNombre: teamName, cancha: 'Cancha A', duracionMinutos: 90, objetivo,
        ejercicios: [{ ejercicioId: 'seed-ex', nombre: 'Rondo 4v2', descripcion: 'Posesion', categoria: 'Tecnica', duracionMinutos: 20 }],
        actualizadoPor: uid.coach1, actualizadoEn: now
      });
    await session('seed-session-1', T1, 'Los Cedros', '2026-12-10', '17:00', 'Posesion y salida');
    await session('seed-session-2', T1, 'Los Cedros', '2026-12-12', '17:00', 'Presion alta');
    // Third session on the team coach1 does NOT manage (unauthorized-write checks).
    await session('seed-session-other-team', T2, 'Halcones', '2026-12-11', '18:00', 'Defensa en bloque');
  });
  await env.cleanup();

  console.log('seed OK (idempotent). Password for every account:', PASSWORD);
  for (const p of people) console.log(`  ${p.email.padEnd(28)} ${p.rol.padEnd(16)} ${p.pending ? '(pending approval)' : ''}`);
}

main().catch((e) => { console.error('seed FAILED:', e.message ?? e); process.exit(1); });
