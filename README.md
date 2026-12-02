# 🗺️ Maprog

**Maprog** es una app Android **libre y de código abierto** para descubrir, grabar, seguir y compartir rutas al aire libre: senderismo, bici, carrera, alpinismo, kayak…

Es un **clon funcional de Wikiloc** hecho por **ingeniería inversa con IA**. Se estudió cómo funciona Wikiloc desde fuera (guías, ayuda oficial, reseñas de las tiendas de apps) y se volvió a programar desde cero. No contiene código, logos, iconos ni textos de Wikiloc. Todo el código es propio y está publicado con licencia GPL-3.0.

> Autor: **Iván Parrado** ([@iparsan](https://github.com/iparsan)) · Proyecto de clase, 2026

---

## 📲 Descargar

Ve a **[Releases](../../releases/latest)** y descarga `Maprog.apk` desde el móvil. Al abrirlo, Android pedirá permiso para instalar apps de origen desconocido. Requiere **Android 8.0** o superior.

Cada vez que se sube código a `main`, GitHub Actions compila un APK nuevo automáticamente.

## ✨ Funciones

La app tiene las mismas tres pestañas que Wikiloc: **Explora · Grabar ruta · Perfil**.

| Wikiloc | Maprog | Cómo está hecho |
|---|---|---|
| Buscador de rutas con mapa a pantalla completa | ✅ Explora con vista **lista / mapa** | Supabase (Postgres) + osmdroid |
| Filtros por actividad, distancia, dificultad, circular, autores que sigues | ✅ | Consultas filtradas en la vista `trail_feed` |
| Orden por popularidad, TrailRank y más recientes | ✅ (TrailRank con fórmula propia, 0–100) | Calculado en SQL |
| «Buscar al mover el mapa» | ✅ | Búsqueda por los límites del mapa visible |
| Ficha de ruta: mapa, estadísticas, perfil de elevación, fotos, waypoints, comentarios | ✅ | Compose + Canvas |
| Grabar con GPS en segundo plano | ✅ Tiempo, distancia, desnivel, velocidad, altitud y precisión | Servicio en primer plano + `LocationManager` (sin Google) |
| Botón rojo de pausa, waypoints con foto y tipo, elevación desplegable | ✅ | Cámara del sistema + FileProvider |
| Seguir ruta: track en naranja, posición en azul, aviso al salirse, aviso cerca de waypoint | ✅ Vibra a más de 40 m de la ruta, avisa al llegar e invierte el sentido | Algoritmo de punto más cercano |
| Rutas guardadas sin conexión | ✅ Guardadas en el móvil y caché de mapas de 300 MB | Room (SQLite) |
| Listas para organizar rutas | ✅ | Room |
| Importar y exportar GPX, abrir .gpx desde otras apps | ✅ | Lector y escritor GPX 1.1 propio |
| Cuentas, perfil, seguir a usuarios, aplausos, comentarios | ✅ | Supabase Auth + RLS |
| Subida automática de rutas grabadas sin cobertura | ✅ | Cola de pendientes |
| Mapas topográficos | ✅ OpenTopoMap y OpenStreetMap | Teselas libres |

**Novedades de la versión 1.3.1**
- **Filtros de selección múltiple:** se pueden marcar a la vez varios tipos de ruta (p. ej. PR y SL), varias comunidades autónomas, varias provincias y varias actividades.
- **Fotos para todos los senderos:** si no hay foto de paisaje junto al trazado, se usa la del pueblo de salida (la del artículo de Wikipedia del pueblo o una foto libre del pueblo), con su autor y licencia.
- **Wikiloc:** registro de diagnóstico (botón «Registro» y, si falla, en el aviso, con «Copiar registro»), aviso automático si la ruta no llega en 20 s y plan B «Abrir en Chrome». Ya no se queda la pantalla en blanco si Wikiloc responde con una página vacía.
- **GPX compartidos:** Maprog acepta archivos GPX compartidos desde cualquier app (Wikiloc, Descargas, WhatsApp…) y abrir el GPX descargado con Chrome.

**Novedades de la versión 1.3.0**
- **Mapas del IGN:** dos capas nuevas en el menú de capas, el **Mapa Topográfico Nacional** («🧭 IGN») y la **foto aérea del PNOA** («📷 Aérea IGN»), junto a OpenStreetMap, OpenTopoMap y Google. Licencia CC BY 4.0 (ign.es / scne.es); los créditos de cada mapa se muestran en una esquina.
- **Rutas sin conexión:** botón «Descargar para usar sin conexión» en la ficha de cualquier ruta (tuyas, publicadas y senderos homologados). Guarda la ruta en el móvil y descarga el mapa topográfico del IGN de una franja de 1,5 km a cada lado del trazado (zoom 11–16; en rutas muy largas, algo menos de zoom), unos 5–30 MB por ruta.
- **Descarga automática al pulsar «Seguir ruta»:** si hay conexión, se descarga en ese momento el mapa de la zona, por si se pierde la cobertura a mitad de camino.
- **Sin conexión, el mapa pasa solo al IGN descargado.** El GPS, la grabación y el aviso de «te has salido de la ruta» ya funcionaban sin internet.
- **Nuevo diseño:** en la ficha, la foto de la zona arriba con el nombre encima, los datos clave (distancia, desnivel, tiempo) en recuadros, la información del sendero en una tarjeta y el mapa en un recuadro redondeado. En las listas, las rutas con foto se ven en tarjetas grandes con la foto a lo ancho (sin franjas) y los senderos homologados sin el «por».
- En Perfil → Guardadas se ve cuántos mapas hay descargados y cuánto ocupan, con un botón para borrarlos. Google Maps no se puede descargar (sus condiciones no lo permiten).

**Novedades de la versión 1.2.6**
- **Fotos de los senderos visibles:** el cargador de imágenes se identifica como «Maprog» (Wikimedia Commons rechazaba con error 403 las peticiones que solo se identificaban como «okhttp»).
- **Tu posición y los marcadores en su sitio:** el punto azul de tu ubicación y los iconos de salida y meta se dibujaban en la esquina superior izquierda del mapa (OpenStreetMap/Topo); ahora salen donde corresponde.

**Novedades de la versión 1.2.5**
- **Senderos oficiales:** los senderos homologados salen ahora únicamente del producto «Senderos FEDME» del Centro de Descargas del CNIG (IGN): 3.460 etapas completas de GR, PR y SL, sin duplicados (cada una con su identificador oficial), con las altitudes del propio archivo. Se revisa la lista oficial cada semana (altas, cambios y bajas). Ya no se usan senderos de OpenStreetMap. Importador: `supabase/functions/importar-fedme`.
- **Foto de cada sendero:** foto libre de la zona (paisaje o montaña) tomada junto al trazado, de Wikimedia Commons, con su autor y licencia bajo la foto en la ficha. Buscador de fotos: `supabase/functions/fotos-senderos`.

**Créditos de los datos (desde la 1.2.5):** senderos homologados © FEDME, obtenidos del Centro de Descargas del CNIG (IGN), licencia CC BY 4.0. Fotos de portada de Wikimedia Commons, cada una con su autor y licencia (CC0, dominio público, CC BY o CC BY-SA) indicados en la app.

**Novedades de la versión 1.2.4**
- **Wikiloc:** arreglada la página en blanco al pulsar «Descarga» pegando el enlace. Cuando el formulario de Wikiloc responde con una página, el navegador la carga tal cual (sin reenviar el formulario) y Maprog recoge el archivo en el paso siguiente.

**Novedades de la versión 1.2.3**
- **Wikiloc, arreglo definitivo de la descarga:** Wikiloc usa enlaces de un solo uso en varios pasos de la descarga. Maprog ya no hace que el navegador repita ninguna petición: lo que Maprog pide se lo entrega tal cual al navegador (con sus redirecciones y cookies), y si es el archivo lo importa. Si aun así fallara, sale una ventana con el error completo y el botón «Abrir en Chrome».

**Novedades de la versión 1.2.2**
- **Wikiloc:** Maprog recuerda las rutas de Wikiloc que ya has importado; si vuelves a abrir o compartir una, la abre directamente desde el móvil (Wikiloc no vuelve a entregar el archivo de una ruta recién descargada). Captura del archivo más amplia y avisos que indican en qué paso falló.

**Novedades de la versión 1.2.1**
- **Wikiloc:** Maprog recoge el archivo en la misma y única petición de descarga (Wikiloc solo lo entrega una vez; antes la segunda petición daba «403») y abre la ruta directamente.
- **Ficha de la ruta:** el mapa queda fijo arriba y ya no tapa el texto; botón de capas con menú para elegir OpenStreetMap, topográfico o Google (normal, satélite, relieve), también en Grabar y Explora.
- **Seguir una ruta lejos del inicio:** en vez de «te has salido de la ruta» indica a cuánto está el inicio y ofrece «Cómo llegar al inicio».

**Novedades de la versión 1.2.0**
- **Senderos homologados de toda España** (GR, PR y SL) en el buscador de Explora, marcados con 🪧. Se importan de OpenStreetMap con una función de Supabase (`supabase/functions/importar-senderos`) que trabaja por provincias y se actualiza cada semana. Las altitudes salen del modelo digital del terreno Copernicus vía Open-Meteo. La dificultad y el tiempo son estimaciones (método tipo MIDE); comprueba siempre la señalización y la información oficial del sendero.
- **Filtros como los de Wikiloc:** cerca de un pueblo o ciudad (con radio en km), tipo de ruta (GR, PR, SL, homologadas o de usuarios), comunidad autónoma y provincia, rango de distancia, desnivel máximo, duración máxima, dificultad, circular y autores que sigo. Nuevos órdenes: más cortas, más largas y más fáciles. El texto busca también por referencia (p. ej. «GR 7»), pueblo y provincia.
- **Wikiloc arreglado:** la descarga ya no da «error 403» (se descarga dentro de la misma sesión del navegador de la app) y los enlaces compartidos desde la app de Wikiloc (también los cortos `loc.wiki`) abren directamente la página de descarga.

**Créditos de los datos:** senderos © colaboradores de OpenStreetMap, con licencia ODbL (openstreetmap.org/copyright). Altitudes: Copernicus DEM GLO-90 (© DLR e.V. / Airbus, Unión Europea) servido por Open-Meteo con licencia CC BY 4.0. Maprog no usa logotipos ni marcas de las federaciones.

**Novedades de la versión 1.1.0**
- Mapas de Google (normal, satélite y relieve) como capas opcionales del botón de capas.
- **Importar desde Wikiloc:** en Perfil (icono de enlace) o con «Compartir → Maprog» desde Wikiloc. Se abre la página oficial de la ruta; el usuario inicia sesión con su cuenta de Wikiloc y pulsa «Descargar → GPX», y Maprog importa ese archivo. No se extraen datos de Wikiloc de forma automática.

**Lo que no se ha copiado** porque en Wikiloc es Premium o necesita servicios de pago: identificador de cimas con realidad aumentada, planificador automático de rutas, seguimiento en directo por enlace y envío a relojes Garmin.

## 🏗️ Arquitectura

```
app/src/main/java/com/iparsan/maprog/
├── MaprogApp.kt            Inicio: configuración de mapas, base de datos y notificaciones
├── data/                   Room (SQLite): rutas, puntos, waypoints y listas · Repo
├── recording/              Recorder (estado de la grabación) · RecordingService (GPS)
├── remote/Social.kt        Supabase: cuentas, rutas, fotos, comentarios, aplausos y seguidores
├── util/                   Cálculos (distancia, desnivel, TrailRank), GPX y formatos
└── ui/                     Jetpack Compose
    ├── explore/            Pestaña Explora
    ├── record/             Pestaña Grabar ruta
    ├── profile/            Perfil, otros usuarios y listas
    ├── trail/              Ficha de ruta
    └── components/         Mapa (osmdroid), perfil de elevación y tarjetas
supabase/schema.sql         Tablas, seguridad RLS, vistas y almacenamiento de fotos
```

**Tecnologías:** Kotlin · Jetpack Compose (Material 3) · Room · osmdroid (OpenStreetMap) · Google Maps SDK (opcional) · Supabase (PostgreSQL, Auth, Storage) · Ktor · Coil · GitHub Actions.

Los mapas por defecto son libres (OpenStreetMap y OpenTopoMap). Desde el botón de capas también se pueden elegir **Google Maps, Google Satélite y Google Relieve**; esas capas solo aparecen si la app se compila con una clave `MAPS_API_KEY` (secreto de GitHub Actions o `local.properties`) y el móvil tiene Google Play Services. Sin clave, Maprog funciona igual solo con mapas libres.

### Detalles técnicos interesantes

- **Desnivel con histéresis.** El GPS tiene un error de altura de ±10 m. Si se sumaran todas las subidas y bajadas, el desnivel saldría inflado, así que solo se cuenta un cambio cuando supera 4 m (`TrackMath.stats`).
- **Seguir ruta sin "saltos".** El punto más cercano se busca en una ventana por delante de tu posición, para no confundirse cuando la ruta pasa dos veces por el mismo sitio.
- **Seguridad.** La clave de Supabase que lleva la app es la pública (*anon*). Lo que cada usuario puede leer o modificar lo controlan las políticas **Row Level Security** de Postgres: solo puedes editar tus rutas, tus comentarios y tus fotos.

## 🛠️ Compilar tú mismo

1. Clona el repositorio y ábrelo con Android Studio (Ladybug o posterior, JDK 17).
2. Para usar tu propio servidor: crea un proyecto gratis en [supabase.com](https://supabase.com), ejecuta `supabase/schema.sql` en el *SQL Editor* y pon tu URL y tu *anon key* en `supabase.properties`.
3. Ejecuta `./gradlew assembleDebug`.

Si compilas sin claves de Supabase, la app funciona igual pero solo en local (grabar, seguir, GPX y listas).

## 🔍 Ingeniería inversa

El análisis de la app original, con la estructura de pantallas, el diagrama de navegación y la comparación de funciones, está en [`docs/ingenieria-inversa.md`](docs/ingenieria-inversa.md).

## 📄 Licencia

[GNU GPL v3.0](LICENSE). Puedes usar, estudiar, modificar y redistribuir Maprog, siempre que tus versiones también sean libres.

Mapas © colaboradores de [OpenStreetMap](https://www.openstreetmap.org/copyright) (ODbL) y [OpenTopoMap](https://opentopomap.org) (CC-BY-SA).

*Wikiloc es una marca de Wikiloc Outdoor SL. Maprog es un proyecto educativo independiente, sin relación con Wikiloc.*
