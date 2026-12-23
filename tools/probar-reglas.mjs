// Prueba database.rules.json contra el emulador de Firebase (no toca la base de datos de verdad).
// 1) java -jar firebase-database-emulator-v4.11.2.jar --host 127.0.0.1 --port 9000
//    (https://storage.googleapis.com/firebase-preview-drop/emulator/firebase-database-emulator-v4.11.2.jar)
// 2) node tools/probar-reglas.mjs
import { readFileSync } from "node:fs";

const BASE = "http://127.0.0.1:9000", NS = "ns=pianopro-pruebas";
const b64 = (o) => Buffer.from(JSON.stringify(o)).toString("base64url");
const token = (uid) => {
  const now = Math.floor(Date.now() / 1000);
  return `${b64({ alg: "none", typ: "JWT" })}.${b64({ sub: uid, user_id: uid, uid, iat: now, exp: now + 3600, aud: "pianopro-pruebas", iss: "https://securetoken.google.com/pianopro-pruebas" })}.`;
};
async function call(uid, method, path, body) {
  const headers = uid === "admin" ? { Authorization: "Bearer owner" } : {};
  const auth = uid && uid !== "admin" ? `&auth=${token(uid)}` : "";
  const r = await fetch(`${BASE}/${path}.json?${NS}${auth}`, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  return { ok: r.ok, status: r.status, value: await r.json().catch(() => null) };
}
let bad = 0, total = 0;
async function expect(name, want, p) {
  const r = await p; total++;
  const good = want ? r.ok : (r.status === 401 || r.status === 403);
  if (!good) { bad++; console.log(`MAL  ${name}: se esperaba ${want ? "permitido" : "denegado"} y dio ${r.status} ${JSON.stringify(r.value)}`); }
  else console.log(`bien ${name}`);
  return r;
}
const yes = (n, p) => expect(n, true, p), no = (n, p) => expect(n, false, p);
const T = { ".sv": "timestamp" };

const rules = await fetch(`${BASE}/.settings/rules.json?${NS}`, { method: "PUT", headers: { Authorization: "Bearer owner" }, body: readFileSync(new URL("../database.rules.json", import.meta.url)) });
if (!rules.ok) { console.log("Las reglas no son válidas:", await rules.text()); process.exit(1); }
const admin = (m, p, b) => call("admin", m, p, b);
const pair = (a, b) => admin("PATCH", "", { [`friends/${a}/${b}`]: { state: "friends", name: b, email: "" }, [`friends/${b}/${a}`]: { state: "friends", name: a, email: "" } });
await admin("PUT", "", null);
// javi = profesor, ana y leo = alumnos, maestro = profesor de javi, otro = nadie
await pair("javi", "ana"); await pair("javi", "leo"); await pair("ana", "leo"); await pair("javi", "maestro");

// Pedir y dar permiso
await no("un desconocido no puede pedir ser profesor", call("otro", "PUT", "teaching/ana/otro", { state: "asked", at: T }));
await no("el profesor no puede darse permiso él mismo", call("javi", "PUT", "teaching/ana/javi", { state: "active", at: T }));
await yes("el profesor lo pide", call("javi", "PUT", "teaching/ana/javi", { state: "asked", at: T }));
await no("pedirlo no basta para leer", call("javi", "GET", "progress/ana"));
await no("el profesor no puede pasar de pedido a permitido", call("javi", "PUT", "teaching/ana/javi", { state: "active", at: T }));
await no("ni tocando solo el estado", call("javi", "PUT", "teaching/ana/javi/state", "active"));
await no("otro no puede dar el permiso por ella", call("leo", "PUT", "teaching/ana/javi", { state: "active", at: T }));
await no("nadie es profesor de sí mismo", call("ana", "PUT", "teaching/ana/ana", { state: "active", at: T }));
await yes("la alumna lo permite", call("ana", "PUT", "teaching/ana/javi", { state: "active", at: T }));
await no("no se puede dar permiso a quien no es amigo", call("ana", "PUT", "teaching/ana/otro", { state: "active", at: T }));

// Progreso: solo hacia el profesor
await yes("la alumna sube su progreso", call("ana", "PUT", "progress/ana", { data: "{}", at: T }));
await yes("el profesor sube el suyo", call("javi", "PUT", "progress/javi", { data: "{}", at: T }));
await yes("el profesor ve el de su alumna", call("javi", "GET", "progress/ana"));
await no("la alumna NO ve el del profesor", call("ana", "GET", "progress/javi"));
await no("otro alumno no ve el de ella", call("leo", "GET", "progress/ana"));
await no("un desconocido no ve el de ella", call("otro", "GET", "progress/ana"));
await no("sin sesión no se ve", call(null, "GET", "progress/ana"));
await no("no se puede leer la lista entera de progresos", call("javi", "GET", "progress"));
await no("el profesor no puede cambiar el progreso", call("javi", "PUT", "progress/ana", { data: "x", at: T }));
await no("la alumna no ve quién enseña a otros", call("ana", "GET", "teaching/leo"));
await no("la alumna no ve los profesores de su profesor", call("ana", "GET", "teaching/javi"));

// Javi, a su vez, alumno de otro
await yes("javi da permiso a su maestro", call("javi", "PUT", "teaching/javi/maestro", { state: "active", at: T }));
await yes("el maestro ve a javi", call("maestro", "GET", "progress/javi"));
await no("el maestro no ve a la alumna de javi", call("maestro", "GET", "progress/ana"));
await no("javi no ve el de su maestro", call("javi", "GET", "progress/maestro"));

// Deberes
const hw = { data: "{\"title\":\"Compases 5 a 8\"}", at: T };
await yes("el profesor manda deberes", call("javi", "PUT", "homework/ana/javi/h1", hw));
await no("un amigo que no es su profesor no puede", call("leo", "PUT", "homework/ana/leo/h1", hw));
await no("ni en nombre del profesor", call("leo", "PUT", "homework/ana/javi/h2", hw));
await no("la alumna no manda deberes al profesor", call("ana", "PUT", "homework/javi/ana/h1", hw));
await no("la alumna no se inventa deberes", call("ana", "PUT", "homework/ana/javi/h9", hw));
await yes("la alumna lee los suyos", call("ana", "GET", "homework/ana"));
await no("otro no los lee", call("leo", "GET", "homework/ana"));
await no("otro no los lee por profesor", call("leo", "GET", "homework/ana/javi"));
await yes("la alumna los marca hechos", call("ana", "PUT", "homework/ana/javi/h1/done", T));
await no("no se marca hecho lo que no existe", call("ana", "PUT", "homework/ana/javi/h7/done", T));
await no("la alumna no cambia el texto", call("ana", "PUT", "homework/ana/javi/h1/data", "otra cosa"));
await yes("el profesor ve que están hechos", call("javi", "GET", "homework/ana/javi"));
await yes("la alumna puede desmarcarlos", call("ana", "DELETE", "homework/ana/javi/h1/done"));
await yes("el profesor los quita", call("javi", "DELETE", "homework/ana/javi/h1"));
await call("javi", "PUT", "homework/ana/javi/h3", hw);

// Quitar el permiso
await yes("la alumna quita el permiso", call("ana", "DELETE", "teaching/ana/javi"));
await no("el profesor deja de ver su progreso", call("javi", "GET", "progress/ana"));
await no("y de mandar deberes", call("javi", "PUT", "homework/ana/javi/h4", hw));
await yes("la alumna borra los deberes de ese profesor", call("ana", "DELETE", "homework/ana/javi"));
await yes("la alumna borra lo que había subido", call("ana", "DELETE", "progress/ana"));
await yes("la alumna puede nombrar profesor sin que lo pida", call("ana", "PUT", "teaching/ana/javi", { state: "active", at: T }));
await yes("el profesor puede dejarlo", call("javi", "DELETE", "teaching/ana/javi"));
// Dejar de ser amigos corta el acceso aunque el permiso siguiera ahí
await call("ana", "PUT", "teaching/ana/javi", { state: "active", at: T });
await yes("ana deja de ser amiga", call("ana", "PATCH", "", { "friends/ana/javi": null, "friends/javi/ana": null }));
await no("sin amistad no hay acceso", call("javi", "GET", "progress/ana"));

// Lo de antes sigue igual
await no("nadie lee la copia de otro", call("javi", "GET", "backups/ana"));
await yes("cada uno guarda su copia", call("ana", "PUT", "backups/ana/tablet/data", "x"));
await no("no se lee la lista de usuarios", call("javi", "GET", "users"));
await yes("un amigo envía una canción", call("leo", "PUT", "inbox/ana/c1", { from: "leo", fromName: "Leo", title: "x", fileName: "x.mid", data: "AA", at: T }));
await no("un desconocido no", call("otro", "PUT", "inbox/ana/c2", { from: "otro", title: "x", data: "AA", at: T }));

// Lo que hacen las versiones anteriores (Amigos, tocar juntos, copia en la nube), con los mismos datos que mandan
await yes("entrar con la cuenta", call("nora", "PATCH", "users/nora", { name: "Nora", email: null, seen: T }));
await yes("quedar conectada", call("nora", "PUT", "users/nora/online", true));
await yes("apuntar su correo", call("nora", "PUT", "emails/nora@gmail,com", "nora"));
await yes("buscar a alguien por su correo", call("javi", "GET", "emails/nora@gmail,com"));
await yes("ver su nombre", call("javi", "GET", "users/nora/name"));
await no("no ver si está conectada sin ser amigos", call("javi", "GET", "users/nora/online"));
await yes("solicitud de amistad", call("javi", "PATCH", "", { "friends/javi/nora": { state: "sent", name: "Nora", email: "n" }, "friends/nora/javi": { state: "received", name: "Javi", email: "j" } }));
await yes("aceptarla", call("nora", "PATCH", "", { "friends/nora/javi/state": "friends", "friends/javi/nora/state": "friends" }));
await yes("leer la lista de amigos propia", call("nora", "GET", "friends/nora"));
await yes("ver si está conectada", call("javi", "GET", "users/nora/online"));
await yes("crear una sesión para tocar", call("javi", "PUT", "sessions/s1", { a: "javi", b: "nora", mode: "duo", call: "none", state: "invited", at: T }));
await yes("invitar", call("javi", "PUT", "invites/nora/s1", { from: "javi", fromName: "Javi", mode: "duo", call: "none", at: T }));
await yes("leer las invitaciones", call("nora", "GET", "invites/nora"));
await yes("contestar en la sesión", call("nora", "PUT", "sessions/s1/state", "declined"));
await yes("quitar la invitación", call("nora", "DELETE", "invites/nora/s1"));
await yes("canción de una playlist", call("javi", "PUT", "inbox/nora/c1", { from: "javi", fromName: "Javi", title: "x", fileName: "x.mid", data: "AA", at: T, group: "g", pos: 0 }));
await yes("guardar la canción recibida", call("nora", "GET", "inbox/nora/c1/data"));
await yes("y quitarla de la bandeja", call("nora", "DELETE", "inbox/nora/c1"));
await yes("resumen de la copia", call("nora", "PUT", "backupsMeta/nora/tab", { name: "Lenovo", at: T, version: "0.20.0", users: ["Nora"], songs: 1, bytes: 10 }));
await yes("lista de copias propias", call("nora", "GET", "backupsMeta/nora"));
await yes("dejar de ser amigos", call("nora", "PATCH", "", { "friends/nora/javi": null, "friends/javi/nora": null }));

console.log(bad ? `\n${bad} de ${total} mal` : `\nLas ${total} comprobaciones bien`);
process.exit(bad ? 1 : 0);
