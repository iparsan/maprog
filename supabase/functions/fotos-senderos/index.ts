// =========================================================
// Maprog · foto de portada para los senderos homologados
// Busca en Wikimedia Commons fotos libres (CC0, dominio público, CC BY, CC BY-SA) tomadas junto al trazado,
// se queda con paisajes y montaña (descarta iglesias por dentro, calles, mapas, escudos, retratos…)
// y guarda el enlace, el autor y la licencia para mostrar el crédito en la app.
//   ?modo=fotos&lote=15   (cabecera x-import-token)
// =========================================================
import { createClient } from "jsr:@supabase/supabase-js@2";

const UA = "Maprog/1.2 (app de senderismo; https://github.com/iparsan/maprog)";
const json = (o: unknown, status = 200) => new Response(JSON.stringify(o), { status, headers: { "Content-Type": "application/json" } });

const BUENAS = /(sierra|pico|peak|monte|montaña|montana|mountain|muntanya|mendi|valle|vall|valley|barranco|barranc|gorge|ca[ñn][oó]n|desfiladero|congost|hoces|r[ií]o\b|riu\b|river|arroyo|cascada|salto de agua|waterfall|lago|laguna|estany|lake|ibón|embalse|pantano|bosque|forest|hayedo|pinar|robledal|encinar|paisaje|landscape|paisatge|vista|view|panor[aá]mic|sendero|senda|trail|path|camino|cam[ií] |cumbre|cima|puerto de|collado|coll |roca|rocas|acantilado|cliff|nieve|snow|naturaleza|nature|parque natural|natural park|paraje|mirador|cueva|dolina|meseta|dehesa|olivar|vi[ñn]edo|costa|cala |playa|monta|pirineo|pyrenees|pirineu|outlook|scenery|hills?\b|colina|cerro|tossal|serra\b|serran[ií]a|puig\b|penya|pe[ñn]a\b|picos|alpujarra|marisma|duna|garganta|cortado|tajo|sima|glaciar|circo de|prado|pradera|meadow|bosc\b|font\b|fuente|nacimiento)/i;
const MALAS = /(interior|retablo|altar|nave |b[oó]veda|vidriera|escudo|coat of arms|blas[oó]n|logo|mapa|map of|\bmap\b|plano|diagram|calle|street|carrer|plaza|pla[çc]a|avenida|coche|\bcar\b|autob[uú]s|\bbus\b|tren\b|train|estaci[oó]n de|retrato|portrait|selfie|persona|people|boda|wedding|fiesta|procesi[oó]n|tumba|grave|l[aá]pida|placa conmemorativa|museo|museum|exposici[oó]n|cuadro|painting|pintura|escultura|sculpture|estatua|statue|documento|document|libro|book|firma|signature|sello|stamp|moneda|coin|bandera|flag|ayuntamiento|town hall|fachada|fa[çc]ade|edificio|building|casa |house|tienda|shop|bar |restaurante|hotel|f[aá]brica|factory|industrial|autopista|carretera n|accidente|incendio de|ruinas? de f[aá]brica|cartel|poster|\.svg|\.png|\.gif|\.tif|iss\d|nasa|view of earth|from space|sat[eé]lite|satellite|esgl[eé]sia|iglesia|church|ermita|capilla|chapel|santuario|castell|castillo|castle|monasterio|monestir|monastery|convento|catedral|cathedral|torre de|ferroviari|ferrocarril|railway|v[ií]a f[eé]rrea|l[ií]nea f[eé]rrea|soterramiento|obras|construction|escalad|climb|colgando|ciclista|cyclist|corredor|runner|carrera|race|marat[oó]n|perro|dog|caballo|horse|vaca|cow|oveja|sheep|insect|mariposa|butterfly|flor de|flower|seta|mushroom|p[aá]jaro|bird|aves?\b|\bcal\b|\bca n|masia|\bmas\b|santuari|granja|farm|cortijo|caser[ií]o|cabaña|refugio interior)/i;
const LICENCIAS_OK = /^(cc0|public domain|pd|cc by(-sa)? ?\d)/i;

function dist(a: { lat: number; lon: number }, b: { lat: number; lon: number }): number {
  const R = 6371000, r = Math.PI / 180;
  const dLat = (b.lat - a.lat) * r, dLon = (b.lon - a.lon) * r;
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(a.lat * r) * Math.cos(b.lat * r) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(h));
}
const limpiar = (html: string) => html.replace(/<[^>]+>/g, " ").replace(/&nbsp;/g, " ").replace(/&amp;/g, "&").replace(/\s+/g, " ").trim();

async function candidatas(lat: number, lon: number, radio: number) {
  const p = new URLSearchParams({
    action: "query", format: "json", formatversion: "2",
    generator: "geosearch", ggscoord: `${lat}|${lon}`, ggsradius: String(radio), ggslimit: "50", ggsnamespace: "6",
    prop: "imageinfo|coordinates", iiprop: "url|size|mime|extmetadata", iiurlwidth: "1024",
    iiextmetadatafilter: "LicenseShortName|Artist|Credit|ImageDescription|Categories|ObjectName",
  });
  const r = await fetch("https://commons.wikimedia.org/w/api.php?" + p, { headers: { "User-Agent": UA }, signal: AbortSignal.timeout(20000) });
  if (!r.ok) throw new Error("Commons " + r.status);
  return ((await r.json()).query?.pages ?? []) as any[];
}

async function fotos(sb: ReturnType<typeof createClient>, lote: number) {
  const { data: rutas, error } = await sb.from("trails").select("id, name, points, start_lat, start_lon")
    .neq("source", "user").eq("photo_checked", false).limit(lote);
  if (error) throw new Error(error.message);
  let conFoto = 0;
  const usadasLote = new Set<string>();
  for (const t of rutas ?? []) {
    const pts: { lat: number; lon: number }[] = t.points ?? [];
    if (!pts.length) { await sb.from("trails").update({ photo_checked: true }).eq("id", t.id); continue; }
    const muestra = [pts[0], pts[Math.floor(pts.length / 2)], pts[pts.length - 1]];
    // Se busca junto al punto medio del sendero (si no hay nada, en un radio mayor)
    let paginas: any[] = [];
    try {
      paginas = await candidatas(muestra[1].lat, muestra[1].lon, 5000);
      if (paginas.length < 5) paginas = paginas.concat(await candidatas(muestra[1].lat, muestra[1].lon, 10000));
    } catch (_) { break; } // Commons no responde: se sigue en la próxima llamada
    const opciones: { puntos: number; ii: any; md: any; licencia: string }[] = [];
    for (const pg of paginas) {
      const ii = pg.imageinfo?.[0];
      const md = ii?.extmetadata ?? {};
      if (!ii || ii.mime !== "image/jpeg" || (ii.width ?? 0) < 900 || (ii.height ?? 0) < 500) continue;
      if ((ii.height ?? 0) > (ii.width ?? 1) * 1.2) continue; // mejor apaisadas para la portada
      const licencia = limpiar(md.LicenseShortName?.value ?? "");
      if (!LICENCIAS_OK.test(licencia)) continue;
      const propio = `${pg.title} ${limpiar(md.ObjectName?.value ?? "")} ${limpiar(md.ImageDescription?.value ?? "")}`;
      const categorias = md.Categories?.value ?? "";
      if (MALAS.test(propio + " " + categorias)) continue;
      // El título o la descripción de la propia foto tienen que hablar de paisaje, montaña o el camino
      const buenasPropias = (propio.match(new RegExp(BUENAS.source, "gi")) ?? []).length;
      if (buenasPropias === 0) continue;
      const buenas = buenasPropias * 3 + Math.min((categorias.match(new RegExp(BUENAS.source, "gi")) ?? []).length, 3);
      const c = pg.coordinates?.[0];
      const cerca = c ? Math.min(...muestra.map((m) => dist(m, { lat: c.lat, lon: c.lon }))) : 10000;
      if (usadasLote.has(ii.descriptionurl)) continue;
      const puntos = Math.min(buenas, 10) - cerca / 1500;
      opciones.push({ puntos, ii, md, licencia });
    }
    // La mejor foto que no se use ya en 3 senderos (etapas seguidas de un GR, por ejemplo)
    opciones.sort((a, b) => b.puntos - a.puntos);
    let mejor: any = null;
    for (const o of opciones.slice(0, 5)) {
      const { count } = await sb.from("trails").select("id", { count: "exact", head: true }).eq("cover_page", o.ii.descriptionurl);
      if ((count ?? 0) < 3) { mejor = o; break; }
    }
    if (mejor) {
      const autor = limpiar(mejor.md.Artist?.value ?? "") || limpiar(mejor.md.Credit?.value ?? "") || "Autor desconocido";
      usadasLote.add(mejor.ii.descriptionurl);
      await sb.from("trails").update({
        cover_url: mejor.ii.thumburl ?? mejor.ii.url,
        cover_page: mejor.ii.descriptionurl,
        cover_attribution: `Foto: ${autor.slice(0, 80)} · ${mejor.licencia} · Wikimedia Commons`,
        photo_checked: true,
      }).eq("id", t.id);
      conFoto++;
    } else {
      await sb.from("trails").update({ photo_checked: true }).eq("id", t.id);
    }
  }
  const { count } = await sb.from("trails").select("id", { count: "exact", head: true }).neq("source", "user").eq("photo_checked", false);
  return { revisadas: rutas?.length ?? 0, conFoto, pendientes: count ?? 0 };
}

Deno.serve(async (req) => {
  const sb = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const { data: tok } = await sb.from("app_secrets").select("value").eq("name", "import_token").maybeSingle();
  if (!tok?.value || req.headers.get("x-import-token") !== tok.value) return json({ error: "no autorizado" }, 401);
  const u = new URL(req.url);
  const lote = Math.max(1, Math.min(30, Number(u.searchParams.get("lote") ?? "15")));
  try {
    return json(await fotos(sb, lote));
  } catch (e) {
    return json({ error: String(e) }, 500);
  }
});
