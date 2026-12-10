package com.iparsan.maprog.remote

import com.iparsan.maprog.BuildConfig
import com.iparsan.maprog.util.TrackPt
import com.iparsan.maprog.util.Wpt
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// ---------- Tablas de Supabase (ver supabase/schema.sql) ----------

@Serializable
data class Profile(
    val id: String,
    val username: String,
    val bio: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

/** Fila de la vista `trail_feed`: la ruta con el nombre del autor y los contadores sociales. */
@Serializable
data class RemoteTrail(
    val id: String,
    /** null en los senderos oficiales (GR/PR/SL) importados de fuentes abiertas */
    @SerialName("user_id") val userId: String? = null,
    val username: String? = null,
    val name: String,
    val description: String = "",
    val activity: String = "hiking",
    val difficulty: Int = 2,
    @SerialName("distance_m") val distanceM: Double = 0.0,
    @SerialName("elev_gain_m") val elevGainM: Double = 0.0,
    @SerialName("elev_loss_m") val elevLossM: Double = 0.0,
    @SerialName("max_ele_m") val maxEleM: Double = 0.0,
    @SerialName("min_ele_m") val minEleM: Double = 0.0,
    @SerialName("moving_time_s") val movingTimeS: Long = 0,
    @SerialName("total_time_s") val totalTimeS: Long = 0,
    val circular: Boolean = false,
    @SerialName("start_lat") val startLat: Double = 0.0,
    @SerialName("start_lon") val startLon: Double = 0.0,
    @SerialName("cover_url") val coverUrl: String? = null,
    @SerialName("photo_count") val photoCount: Int = 0,
    @SerialName("waypoint_count") val waypointCount: Int = 0,
    @SerialName("claps_count") val clapsCount: Int = 0,
    @SerialName("comments_count") val commentsCount: Int = 0,
    @SerialName("trail_rank") val trailRank: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
    /** "user" = ruta de un usuario; "osm" = sendero homologado importado de OpenStreetMap */
    val source: String = "user",
    @SerialName("trail_type") val trailType: String? = null,
    val ref: String? = null,
    val province: String? = null,
    val community: String? = null,
    val town: String? = null,
    val operator: String? = null,
    @SerialName("source_url") val sourceUrl: String? = null,
    val attribution: String? = null,
    /** Crédito de la foto de portada (autor y licencia) y su página de origen */
    @SerialName("cover_attribution") val coverAttribution: String? = null,
    @SerialName("cover_page") val coverPage: String? = null,
) {
    val official: Boolean get() = source != "user"
}

/** Pueblo o ciudad (para el filtro "Cerca de"). */
@Serializable
data class Place(
    val id: Long,
    val name: String,
    val lat: Double,
    val lon: Double,
    val province: String? = null,
)

/** Datos pesados de la ruta (el track completo y los waypoints), en la tabla `trails`. */
@Serializable
data class RemoteTrailGeometry(
    val id: String,
    val points: List<TrackPt> = emptyList(),
    val waypoints: List<Wpt> = emptyList(),
)

@Serializable
data class NewTrail(
    @SerialName("user_id") val userId: String,
    val name: String,
    val description: String,
    val activity: String,
    val difficulty: Int,
    @SerialName("distance_m") val distanceM: Double,
    @SerialName("elev_gain_m") val elevGainM: Double,
    @SerialName("elev_loss_m") val elevLossM: Double,
    @SerialName("max_ele_m") val maxEleM: Double,
    @SerialName("min_ele_m") val minEleM: Double,
    @SerialName("moving_time_s") val movingTimeS: Long,
    @SerialName("total_time_s") val totalTimeS: Long,
    val circular: Boolean,
    @SerialName("start_lat") val startLat: Double,
    @SerialName("start_lon") val startLon: Double,
    @SerialName("is_public") val isPublic: Boolean,
    @SerialName("cover_url") val coverUrl: String?,
    val points: List<TrackPt>,
    val waypoints: List<Wpt>,
)

@Serializable
data class IdOnly(val id: String)

@Serializable
data class Comment(
    val id: String? = null,
    @SerialName("trail_id") val trailId: String,
    @SerialName("user_id") val userId: String,
    val username: String? = null,
    val text: String,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class NewComment(@SerialName("trail_id") val trailId: String, @SerialName("user_id") val userId: String, val text: String)

@Serializable
data class Clap(@SerialName("trail_id") val trailId: String, @SerialName("user_id") val userId: String)

@Serializable
data class Follow(@SerialName("follower_id") val followerId: String, @SerialName("followee_id") val followeeId: String)

@Serializable
data class ProfileUpdate(val bio: String)

/** Filtros del buscador de Explora. */
data class SearchQuery(
    val text: String = "",
    /** Actividades elegidas (vacío = todas) */
    val activities: Set<String> = emptySet(),
    val minDistanceKm: Int? = null,
    val maxDistanceKm: Int? = null,
    val maxDifficulty: Int? = null,
    val maxElevGainM: Int? = null,
    val maxHours: Int? = null,
    val onlyCircular: Boolean = false,
    /** Tipos elegidos: "GR", "PR", "SL" y/o "USUARIO" (vacío = todos). Se pueden elegir varios a la vez. */
    val trailKinds: Set<String> = emptySet(),
    /** Comunidades y provincias elegidas (vacío = toda España). Se pueden elegir varias. */
    val communities: Set<String> = emptySet(),
    val provinces: Set<String> = emptySet(),
    /** "Cerca de": pueblo elegido y radio en km */
    val near: Place? = null,
    val radiusKm: Int = 15,
    val sort: Sort = Sort.POPULAR,
    /** límites del mapa: sur, oeste, norte, este (opción "Buscar al mover el mapa") */
    val bbox: DoubleArray? = null,
    val authorId: String? = null,
    val followedOnly: Boolean = false,
)

enum class Sort(val label: String) {
    POPULAR("Más populares"), TRAILRANK("Mejor puntuadas"), RECENT("Más recientes"),
    SHORTEST("Más cortas"), LONGEST("Más largas"), EASIEST("Más fáciles"),
}

/** Comunidades y provincias de España (para los filtros). */
object Spain {
    val communities: Map<String, List<String>> = linkedMapOf(
        "Andalucía" to listOf("Almería", "Cádiz", "Córdoba", "Granada", "Huelva", "Jaén", "Málaga", "Sevilla"),
        "Aragón" to listOf("Huesca", "Teruel", "Zaragoza"),
        "Asturias" to listOf("Asturias"),
        "Illes Balears" to listOf("Illes Balears"),
        "Canarias" to listOf("Las Palmas", "Santa Cruz de Tenerife"),
        "Cantabria" to listOf("Cantabria"),
        "Castilla-La Mancha" to listOf("Albacete", "Ciudad Real", "Cuenca", "Guadalajara", "Toledo"),
        "Castilla y León" to listOf("Ávila", "Burgos", "León", "Palencia", "Salamanca", "Segovia", "Soria", "Valladolid", "Zamora"),
        "Cataluña" to listOf("Barcelona", "Girona", "Lleida", "Tarragona"),
        "Comunitat Valenciana" to listOf("Alicante", "Castellón", "Valencia"),
        "Extremadura" to listOf("Badajoz", "Cáceres"),
        "Galicia" to listOf("A Coruña", "Lugo", "Ourense", "Pontevedra"),
        "Comunidad de Madrid" to listOf("Madrid"),
        "Región de Murcia" to listOf("Murcia"),
        "Navarra" to listOf("Navarra"),
        "País Vasco" to listOf("Álava", "Bizkaia", "Gipuzkoa"),
        "La Rioja" to listOf("La Rioja"),
        "Ceuta" to listOf("Ceuta"),
        "Melilla" to listOf("Melilla"),
    )
}

/**
 * Toda la parte social de Maprog contra Supabase (Auth + Postgres + Storage).
 * Si la app se compila sin claves, [enabled] es false y la app funciona solo en local.
 */
object Social {
    val enabled: Boolean = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    val client: SupabaseClient? by lazy {
        if (!enabled) null else createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) {
            install(Auth)
            install(Postgrest)
            install(Storage)
        }
    }

    private fun c(): SupabaseClient = client ?: error("La parte social no está configurada")

    // ---------- Cuenta ----------

    fun currentUserId(): String? = client?.auth?.currentUserOrNull()?.id
    fun currentEmail(): String? = client?.auth?.currentUserOrNull()?.email

    suspend fun signUp(email: String, password: String, username: String) {
        c().auth.signUpWith(Email) {
            this.email = email
            this.password = password
            data = buildJsonObject { put("username", username) }
        }
    }

    suspend fun signIn(email: String, password: String) {
        c().auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    suspend fun signOut() { client?.auth?.signOut() }

    suspend fun profile(userId: String): Profile? =
        c().from("profiles").select { filter { eq("id", userId) } }.decodeSingleOrNull<Profile>()

    suspend fun updateBio(bio: String) {
        val uid = currentUserId() ?: return
        c().from("profiles").update(ProfileUpdate(bio)) { filter { eq("id", uid) } }
    }

    // ---------- Explora ----------

    suspend fun search(q: SearchQuery, limit: Long = 60): List<RemoteTrail> {
        val followed = if (q.followedOnly) following(currentUserId() ?: return emptyList()) else null
        if (followed != null && followed.isEmpty()) return emptyList()
        return c().from("trail_feed").select {
            filter {
                if (q.text.isNotBlank()) {
                    // El texto se busca en el nombre, la referencia (GR 7, PR-A 23…), el pueblo y la provincia
                    val t = "%${q.text.trim()}%"
                    or {
                        ilike("name", t); ilike("ref", t); ilike("town", t); ilike("province", t)
                    }
                }
                if (q.activities.isNotEmpty()) isIn("activity", q.activities.toList())
                q.minDistanceKm?.let { gte("distance_m", it * 1000.0) }
                q.maxDistanceKm?.let { lte("distance_m", it * 1000.0) }
                q.maxDifficulty?.let { lte("difficulty", it) }
                q.maxElevGainM?.let { lte("elev_gain_m", it.toDouble()) }
                q.maxHours?.let { lte("total_time_s", it * 3600L) }
                if (q.onlyCircular) eq("circular", true)
                // trail_kind (vista trail_feed): GR, PR, SL o USUARIO
                if (q.trailKinds.isNotEmpty()) isIn("trail_kind", q.trailKinds.toList())
                // Zona: provincias elegidas + todas las provincias de las comunidades en las que no se ha elegido ninguna
                if (q.provinces.isNotEmpty()) {
                    val todas = q.provinces + q.communities
                        .filter { c -> Spain.communities[c].orEmpty().none { it in q.provinces } }
                        .flatMap { Spain.communities[it].orEmpty() }
                    isIn("province", todas.toList())
                } else if (q.communities.isNotEmpty()) isIn("community", q.communities.toList())
                q.near?.let { p ->
                    // Caja alrededor del pueblo: 1° de latitud ≈ 111 km
                    val dLat = q.radiusKm / 111.0
                    val dLon = q.radiusKm / (111.0 * kotlin.math.cos(Math.toRadians(p.lat)))
                    gte("start_lat", p.lat - dLat); lte("start_lat", p.lat + dLat)
                    gte("start_lon", p.lon - dLon); lte("start_lon", p.lon + dLon)
                }
                q.authorId?.let { eq("user_id", it) }
                followed?.let { isIn("user_id", it) }
                q.bbox?.let { b ->
                    gte("start_lat", b[0]); lte("start_lat", b[2])
                    gte("start_lon", b[1]); lte("start_lon", b[3])
                }
            }
            when (q.sort) {
                Sort.POPULAR -> order("claps_count", Order.DESCENDING)
                Sort.TRAILRANK -> order("trail_rank", Order.DESCENDING)
                Sort.RECENT -> order("created_at", Order.DESCENDING)
                Sort.SHORTEST -> order("distance_m", Order.ASCENDING)
                Sort.LONGEST -> order("distance_m", Order.DESCENDING)
                Sort.EASIEST -> order("difficulty", Order.ASCENDING)
            }
            limit(limit)
        }.decodeList<RemoteTrail>().let { list ->
            // Con "Cerca de", se quitan las esquinas de la caja y se ordena por cercanía si no hay otro orden
            val p = q.near ?: return@let list
            val inRadius = list.filter { distKm(p.lat, p.lon, it.startLat, it.startLon) <= q.radiusKm }
            if (q.sort == Sort.POPULAR) inRadius.sortedBy { distKm(p.lat, p.lon, it.startLat, it.startLon) } else inRadius
        }
    }

    private fun distKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = Math.PI / 180
        val h = Math.sin((lat2 - lat1) * r / 2).let { it * it } +
            Math.cos(lat1 * r) * Math.cos(lat2 * r) * Math.sin((lon2 - lon1) * r / 2).let { it * it }
        return 12742 * Math.asin(Math.sqrt(h))
    }

    /** Pueblos y ciudades cuyo nombre empieza por (o contiene) el texto. */
    suspend fun places(text: String): List<Place> {
        if (text.trim().length < 2) return emptyList()
        return c().from("places").select {
            filter { ilike("name", "%${text.trim()}%") }
            order("kind", Order.ASCENDING) // city, town, village
            limit(15)
        }.decodeList<Place>()
    }

    suspend fun trail(id: String): RemoteTrail? =
        c().from("trail_feed").select { filter { eq("id", id) } }.decodeSingleOrNull<RemoteTrail>()

    suspend fun geometry(id: String): RemoteTrailGeometry? =
        c().from("trails").select(io.github.jan.supabase.postgrest.query.Columns.list("id", "points", "waypoints")) {
            filter { eq("id", id) }
        }.decodeSingleOrNull<RemoteTrailGeometry>()

    // ---------- Subir rutas y fotos ----------

    suspend fun uploadPhoto(bytes: ByteArray, name: String): String {
        val uid = currentUserId() ?: error("Inicia sesión")
        val path = "$uid/${System.currentTimeMillis()}_$name"
        val bucket = c().storage.from("photos")
        bucket.upload(path, bytes) { upsert = true }
        return bucket.publicUrl(path)
    }

    suspend fun uploadTrail(t: NewTrail): String =
        c().from("trails").insert(t) { select(io.github.jan.supabase.postgrest.query.Columns.list("id")) }.decodeSingle<IdOnly>().id

    suspend fun deleteTrail(id: String) { c().from("trails").delete { filter { eq("id", id) } } }

    // ---------- Comunidad ----------

    suspend fun comments(trailId: String): List<Comment> =
        c().from("comment_feed").select {
            filter { eq("trail_id", trailId) }
            order("created_at", Order.ASCENDING)
        }.decodeList<Comment>()

    suspend fun addComment(trailId: String, text: String) {
        val uid = currentUserId() ?: error("Inicia sesión para comentar")
        c().from("comments").insert(NewComment(trailId, uid, text))
    }

    suspend fun hasClapped(trailId: String): Boolean {
        val uid = currentUserId() ?: return false
        return c().from("claps").select { filter { eq("trail_id", trailId); eq("user_id", uid) } }.decodeList<Clap>().isNotEmpty()
    }

    suspend fun toggleClap(trailId: String): Boolean {
        val uid = currentUserId() ?: error("Inicia sesión para aplaudir")
        return if (hasClapped(trailId)) {
            c().from("claps").delete { filter { eq("trail_id", trailId); eq("user_id", uid) } }
            false
        } else {
            c().from("claps").insert(Clap(trailId, uid))
            true
        }
    }

    suspend fun following(userId: String): List<String> =
        c().from("follows").select { filter { eq("follower_id", userId) } }.decodeList<Follow>().map { it.followeeId }

    suspend fun followers(userId: String): List<String> =
        c().from("follows").select { filter { eq("followee_id", userId) } }.decodeList<Follow>().map { it.followerId }

    suspend fun isFollowing(userId: String): Boolean {
        val me = currentUserId() ?: return false
        return following(me).contains(userId)
    }

    suspend fun toggleFollow(userId: String): Boolean {
        val me = currentUserId() ?: error("Inicia sesión para seguir a otros")
        return if (isFollowing(userId)) {
            c().from("follows").delete { filter { eq("follower_id", me); eq("followee_id", userId) } }
            false
        } else {
            c().from("follows").insert(Follow(me, userId))
            true
        }
    }

    suspend fun profiles(ids: List<String>): List<Profile> =
        if (ids.isEmpty()) emptyList() else c().from("profiles").select { filter { isIn("id", ids) } }.decodeList<Profile>()

    suspend fun searchPeople(text: String): List<Profile> =
        c().from("profiles").select {
            filter { ilike("username", "%${text.trim()}%") }
            limit(30)
        }.decodeList<Profile>()
}
