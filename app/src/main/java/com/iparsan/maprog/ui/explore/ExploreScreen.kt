package com.iparsan.maprog.ui.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.iparsan.maprog.MaprogApp
import com.iparsan.maprog.remote.Place
import com.iparsan.maprog.remote.Profile
import com.iparsan.maprog.remote.RemoteTrail
import com.iparsan.maprog.remote.SearchQuery
import com.iparsan.maprog.remote.Social
import com.iparsan.maprog.remote.Sort
import com.iparsan.maprog.remote.Spain
import com.iparsan.maprog.ui.components.Avatar
import com.iparsan.maprog.ui.components.MapPrefs
import com.iparsan.maprog.ui.components.MapPin
import com.iparsan.maprog.ui.components.OsmMap
import com.iparsan.maprog.ui.components.TrailCard
import com.iparsan.maprog.util.Activity
import com.iparsan.maprog.util.Difficulty
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(onOpenRemote: (String) -> Unit, onOpenLocal: (Long) -> Unit, onOpenUser: (String) -> Unit) {
    val repo = MaprogApp.instance.repo
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    var text by rememberSaveable { mutableStateOf("") }
    var query by remember { mutableStateOf(SearchQuery()) }
    var mapMode by rememberSaveable { mutableStateOf(false) }
    var searchOnMove by rememberSaveable { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<RemoteTrail>>(emptyList()) }
    var people by remember { mutableStateOf<List<Profile>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<RemoteTrail?>(null) }
    var searchTab by rememberSaveable { mutableIntStateOf(0) } // 0 rutas, 1 personas
    var moveJob by remember { mutableStateOf<Job?>(null) }
    val localTrails by repo.trails.allTrails().collectAsState(initial = emptyList())

    fun doSearch(q: SearchQuery = query) {
        if (!Social.enabled) return
        scope.launch {
            loading = true; error = null
            try {
                results = Social.search(q)
                people = if (q.text.isNotBlank()) Social.searchPeople(q.text) else emptyList()
            } catch (e: Exception) { error = "No se pudo conectar: ${e.message}" }
            loading = false
        }
    }

    LaunchedEffect(Unit) { if (results.isEmpty()) doSearch() }

    Column(Modifier.fillMaxSize()) {
        // ---- Buscador ----
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
            placeholder = { Text("Busca un lugar o una ruta") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (text.isNotEmpty()) IconButton(onClick = { text = ""; query = query.copy(text = ""); doSearch(query) }) { Icon(Icons.Filled.Close, "Borrar") }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { query = query.copy(text = text, bbox = null); doSearch(query) }),
        )

        // ---- Barra: filtros, orden y lista/mapa ----
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AssistChip(onClick = { showFilters = true }, label = { Text("Filtros" + activeFilters(query)) }, leadingIcon = { Icon(Icons.Filled.FilterList, null) })
            Spacer(Modifier.padding(4.dp))
            Box {
                AssistChip(onClick = { sortMenu = true }, label = { Text(query.sort.label) }, leadingIcon = { Icon(Icons.Filled.Sort, null) })
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    Sort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { sortMenu = false; query = query.copy(sort = s); doSearch(query) })
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(selected = !mapMode, onClick = { mapMode = false }, shape = SegmentedButtonDefaults.itemShape(0, 2), icon = {}) { Icon(Icons.Filled.List, "Lista") }
                SegmentedButton(selected = mapMode, onClick = { mapMode = true }, shape = SegmentedButtonDefaults.itemShape(1, 2), icon = {}) { Icon(Icons.Filled.Map, "Mapa") }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())

        if (!Social.enabled) {
            Text(
                "La comunidad no está configurada en esta compilación. Estas son las rutas de tu móvil.",
                Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall,
            )
            LazyColumn {
                items(localTrails, key = { it.id }) { t ->
                    TrailCard(t.name, t.activity, t.distanceM, t.elevGainM, t.difficulty, t.authorName, null, null, null) { onOpenLocal(t.id) }
                }
            }
            return@Column
        }

        error?.let { Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }

        if (mapMode) {
            Box(Modifier.fillMaxSize()) {
                OsmMap(
                    modifier = Modifier.fillMaxSize(),
                    layer = MapPrefs.layer,
                    pins = results.map { r ->
                        MapPin(r.startLat, r.startLon, r.name, if (r.official) "🪧" else Activity.of(r.activity).emoji) { selected = r }
                    },
                    onMapMoved = { box ->
                        if (searchOnMove) {
                            moveJob?.cancel()
                            moveJob = scope.launch {
                                delay(700)
                                query = query.copy(bbox = doubleArrayOf(box.latSouth, box.lonWest, box.latNorth, box.lonEast))
                                doSearch(query)
                            }
                        }
                    },
                )
                Row(
                    Modifier.align(Alignment.TopCenter).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Surface(shape = MaterialTheme.shapes.large, tonalElevation = 3.dp, shadowElevation = 3.dp) {
                        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Buscar al mover el mapa", style = MaterialTheme.typography.labelMedium)
                            Switch(checked = searchOnMove, onCheckedChange = { searchOnMove = it }, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                }
                com.iparsan.maprog.ui.components.LayerPicker(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
                selected?.let { r ->
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)) {
                        TrailCard(r.name, r.activity, r.distanceM, r.elevGainM, r.difficulty, authorLabel(r), r.trailRank, r.clapsCount, r.coverUrl) { onOpenRemote(r.id) }
                    }
                }
            }
        } else {
            if (query.text.isNotBlank() && people.isNotEmpty()) {
                TabRow(selectedTabIndex = searchTab) {
                    Tab(selected = searchTab == 0, onClick = { searchTab = 0 }, text = { Text("Rutas (${results.size})") })
                    Tab(selected = searchTab == 1, onClick = { searchTab = 1 }, text = { Text("Personas (${people.size})") })
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                if (searchTab == 1 && people.isNotEmpty() && query.text.isNotBlank()) {
                    items(people, key = { it.id }) { p ->
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(p.username)
                            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                Text(p.username, fontWeight = FontWeight.Bold)
                                if (!p.bio.isNullOrBlank()) Text(p.bio, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            TextButton(onClick = { onOpenUser(p.id) }) { Text("Ver perfil") }
                        }
                    }
                } else {
                    if (results.isEmpty() && !loading) {
                        item {
                            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("🧭", style = MaterialTheme.typography.displayMedium)
                                Text("No hay rutas con estos filtros", fontWeight = FontWeight.Bold)
                                Text("Prueba otra zona, quita filtros o sé el primero en subir una ruta desde «Grabar ruta».",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    items(results, key = { it.id }) { r ->
                        TrailCard(r.name, r.activity, r.distanceM, r.elevGainM, r.difficulty, authorLabel(r), r.trailRank, r.clapsCount, r.coverUrl) { onOpenRemote(r.id) }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (showFilters) {
        ModalBottomSheet(onDismissRequest = { showFilters = false }) {
            FiltersSheet(query) { q -> query = q; showFilters = false; doSearch(q) }
        }
    }
}

/** Texto bajo el nombre de la ruta: el autor, o para los senderos oficiales "🪧 GR 7 · Pueblo, Provincia". */
private fun authorLabel(r: RemoteTrail): String? {
    if (!r.official) return r.username
    val lugar = listOfNotNull(r.town, r.province).distinct().joinToString(", ")
    return listOfNotNull(r.ref?.let { "🪧 $it" } ?: "🪧 Sendero ${r.trailType ?: ""}".trim(), lugar.ifBlank { null }).joinToString(" · ")
}

private fun activeFilters(q: SearchQuery): String {
    val n = listOfNotNull(
        q.activities.takeIf { it.isNotEmpty() }, q.minDistanceKm, q.maxDistanceKm, q.maxDifficulty, q.maxElevGainM, q.maxHours,
        if (q.onlyCircular) 1 else null, if (q.followedOnly) 1 else null,
        q.trailKinds.takeIf { it.isNotEmpty() }, q.communities.takeIf { it.isNotEmpty() }, q.provinces.takeIf { it.isNotEmpty() }, q.near,
    ).size
    return if (n > 0) " ($n)" else ""
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FiltersSheet(initial: SearchQuery, onApply: (SearchQuery) -> Unit) {
    val scope = rememberCoroutineScope()
    // Selección múltiple: conjuntos de valores elegidos (vacío = todos)
    var activities by remember { mutableStateOf(initial.activities) }
    var kinds by remember { mutableStateOf(initial.trailKinds) }
    // Distancia en km: 0 = sin mínimo, 100 = sin máximo
    var distRange by remember { mutableStateOf((initial.minDistanceKm ?: 0).toFloat()..(initial.maxDistanceKm ?: 100).toFloat()) }
    var maxDiff by remember { mutableStateOf((initial.maxDifficulty ?: 0).toFloat()) }
    var maxGain by remember { mutableStateOf((initial.maxElevGainM ?: 0).toFloat()) }
    var maxHours by remember { mutableStateOf((initial.maxHours ?: 0).toFloat()) }
    var circular by remember { mutableStateOf(initial.onlyCircular) }
    var followed by remember { mutableStateOf(initial.followedOnly) }
    var communities by remember { mutableStateOf(initial.communities) }
    var provinces by remember { mutableStateOf(initial.provinces) }
    var near by remember { mutableStateOf(initial.near) }
    var radius by remember { mutableStateOf(initial.radiusKm.toFloat()) }
    var placeText by remember { mutableStateOf("") }
    var placeResults by remember { mutableStateOf<List<Place>>(emptyList()) }

    LaunchedEffect(placeText) {
        delay(350)
        placeResults = try { Social.places(placeText) } catch (_: Exception) { emptyList() }
    }

    Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("Filtros", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        // ---- Cerca de (pueblo o ciudad) ----
        Spacer(Modifier.height(12.dp))
        Text("Cerca de", fontWeight = FontWeight.Bold)
        if (near != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("📍 ${near!!.name}" + (near!!.province?.let { " ($it)" } ?: ""), Modifier.weight(1f))
                TextButton(onClick = { near = null }) { Text("Quitar") }
            }
            Text("Radio: ${radius.toInt()} km")
            Slider(value = radius, onValueChange = { radius = it }, valueRange = 5f..50f, steps = 8)
        } else {
            OutlinedTextField(
                value = placeText, onValueChange = { placeText = it },
                placeholder = { Text("Pueblo o ciudad (p. ej. Lanjarón)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            placeResults.forEach { p ->
                Text(
                    "📍 ${p.name}" + (p.province?.let { " · $it" } ?: ""),
                    Modifier.fillMaxWidth().clickable { near = p; placeText = ""; placeResults = emptyList() }.padding(vertical = 8.dp),
                )
            }
        }

        // ---- Tipo de ruta (se pueden marcar varios: p. ej. PR y SL a la vez) ----
        Spacer(Modifier.height(12.dp))
        Text("Tipo de ruta (puedes marcar varios)", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = kinds.isEmpty(), onClick = { kinds = emptySet() }, label = { Text("Todas") })
            listOf("GR" to "🪧 GR", "PR" to "🪧 PR", "SL" to "🪧 SL", "USUARIO" to "👤 De usuarios").forEach { (k, l) ->
                FilterChip(selected = k in kinds, onClick = { kinds = kinds.toggle(k) }, label = { Text(l) })
            }
        }

        // ---- Comunidades y provincias (varias a la vez) ----
        Spacer(Modifier.height(12.dp))
        Text("Comunidad autónoma (puedes marcar varias)", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = communities.isEmpty(), onClick = { communities = emptySet(); provinces = emptySet() }, label = { Text("Toda España") })
            Spain.communities.keys.forEach { c ->
                FilterChip(selected = c in communities, onClick = {
                    communities = communities.toggle(c)
                    // Si se quita una comunidad, se quitan también sus provincias
                    if (c !in communities) provinces = provinces - Spain.communities[c].orEmpty().toSet()
                }, label = { Text(c) })
            }
        }
        val provs = communities.flatMap { Spain.communities[it].orEmpty() }
        if (provs.size > communities.size) {
            Spacer(Modifier.height(8.dp))
            Text("Provincia (opcional, puedes marcar varias)", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = provinces.isEmpty(), onClick = { provinces = emptySet() }, label = { Text("Todas") })
                provs.forEach { p -> FilterChip(selected = p in provinces, onClick = { provinces = provinces.toggle(p) }, label = { Text(p) }) }
            }
        }

        // ---- Actividad (varias a la vez) ----
        Spacer(Modifier.height(12.dp))
        Text("Actividad (puedes marcar varias)", fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = activities.isEmpty(), onClick = { activities = emptySet() }, label = { Text("Todas") })
            Activity.entries.forEach { a ->
                FilterChip(selected = a.key in activities, onClick = { activities = activities.toggle(a.key) }, label = { Text("${a.emoji} ${a.label}") })
            }
        }

        // ---- Distancia, desnivel, duración, dificultad ----
        Spacer(Modifier.height(12.dp))
        val dMin = distRange.start.toInt(); val dMax = distRange.endInclusive.toInt()
        Text(
            "Distancia: " + when {
                dMin == 0 && dMax >= 100 -> "cualquiera"
                dMax >= 100 -> "más de $dMin km"
                else -> "$dMin – $dMax km"
            },
            fontWeight = FontWeight.Bold,
        )
        RangeSlider(value = distRange, onValueChange = { distRange = it }, valueRange = 0f..100f, steps = 19)
        Text("Desnivel positivo máximo: " + if (maxGain < 1) "sin límite" else "${maxGain.toInt()} m", fontWeight = FontWeight.Bold)
        Slider(value = maxGain, onValueChange = { maxGain = it }, valueRange = 0f..2000f, steps = 19)
        Text("Duración máxima: " + if (maxHours < 1) "sin límite" else "${maxHours.toInt()} h", fontWeight = FontWeight.Bold)
        Slider(value = maxHours, onValueChange = { maxHours = it }, valueRange = 0f..12f, steps = 11)
        Text("Dificultad máxima: " + if (maxDiff < 1) "cualquiera" else Difficulty.label(maxDiff.toInt()), fontWeight = FontWeight.Bold)
        Slider(value = maxDiff, onValueChange = { maxDiff = it }, valueRange = 0f..5f, steps = 4)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Solo rutas circulares", Modifier.weight(1f))
            Switch(checked = circular, onCheckedChange = { circular = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Solo de autores que sigo", Modifier.weight(1f))
            Switch(checked = followed, onCheckedChange = { followed = it }, enabled = Social.currentUserId() != null)
        }
        Spacer(Modifier.height(12.dp))
        Row {
            TextButton(onClick = { onApply(SearchQuery(text = initial.text, sort = initial.sort)) }) { Text("Quitar filtros") }
            Spacer(Modifier.weight(1f))
            Button(onClick = {
                onApply(initial.copy(
                    activities = activities,
                    trailKinds = kinds,
                    minDistanceKm = dMin.takeIf { it >= 1 },
                    maxDistanceKm = dMax.takeIf { it < 100 },
                    maxDifficulty = maxDiff.toInt().takeIf { it >= 1 },
                    maxElevGainM = maxGain.toInt().takeIf { it >= 1 },
                    maxHours = maxHours.toInt().takeIf { it >= 1 },
                    onlyCircular = circular,
                    followedOnly = followed,
                    communities = communities,
                    provinces = provinces,
                    near = near,
                    radiusKm = radius.toInt(),
                    // Al elegir un pueblo, se deja de limitar a la parte del mapa que se ve
                    bbox = if (near != null) null else initial.bbox,
                ))
            }) { Text("Aplicar filtros") }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Añade el valor si no está y lo quita si ya estaba (para los filtros de selección múltiple). */
private fun Set<String>.toggle(v: String): Set<String> = if (v in this) this - v else this + v
