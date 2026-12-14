package com.example.librarysync.data

import com.example.librarysync.domain.model.EpicSession
import com.example.librarysync.domain.model.Game
import com.example.librarysync.domain.model.GamePlatform
import io.ktor.client.HttpClient
import io.ktor.client.request.basicAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Epic, with his own application credentials.
 *
 * The app ships nothing of Epic's: he registers the client himself, enters its id and secret, and
 * this class redeems the code Epic's own sign-in page returns using that pair. Nothing here knows
 * any Epic client id, and no secret is ever logged.
 */
class EpicRepository(
    private val client: HttpClient = createPlatformHttpClient(),
) {
    var lastDiagnostics: String? = null
        private set

    /** Turns the code Epic's page returned into a session, with his client id and secret. */
    suspend fun redeem(credentials: EpicCredentials, code: String): Result<EpicSession> = runCatching {
        val response = client.post(TOKEN_URL) {
            basicAuth(credentials.clientId, credentials.clientSecret)
            contentType(ContentType.Application.FormUrlEncoded)
            setBody(
                listOf(
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "token_type" to "eg1",
                ).joinToString("&") { (k, v) -> k + "=" + v },
            )
        }
        val body = response.bodyAsText()
        if (response.status.value !in 200..299) {
            lastDiagnostics = "Epic refused the credentials: HTTP " + response.status.value
            throw IllegalStateException(
                "Epic refused these credentials (HTTP " + response.status.value + ").",
            )
        }
        val json = Json.parseToJsonElement(body).jsonObject
        val accessToken = json["access_token"]?.jsonPrimitive?.content.orEmpty()
        val accountId = json["account_id"]?.jsonPrimitive?.content.orEmpty()
        if (accessToken.isBlank() || accountId.isBlank()) {
            lastDiagnostics = "Epic answered without a session"
            throw IllegalStateException("Epic answered without a session.")
        }
        EpicSession(
            accountId = accountId,
            displayName = json["displayName"]?.jsonPrimitive?.content,
            accessToken = accessToken,
            refreshToken = json["refresh_token"]?.jsonPrimitive?.content,
            lastSyncedLabel = "Never",
        )
    }

    /**
     * His library, as Epic's library service lists it, with titles and covers from Epic's own
     * catalog. A record the catalog does not describe keeps its app name rather than a made-up
     * title, and a game with no portrait art keeps no art.
     */
    suspend fun fetchLibrary(session: EpicSession): Result<List<Game>> = runCatching {
        val response = client.get(LIBRARY_URL) {
            header(HttpHeaders.Authorization, "Bearer " + session.accessToken)
        }
        if (response.status.value !in 200..299) {
            lastDiagnostics = "Epic library answered HTTP " + response.status.value
            throw IllegalStateException(
                "Epic's library answered HTTP " + response.status.value + ".",
            )
        }
        val body = response.bodyAsText()
        val root = Json.parseToJsonElement(body)
        val records = recordsOf(root)
        val byNamespace = records.groupBy { it.namespace }
        val catalog = mutableMapOf<String, CatalogItem>()
        for ((namespace, items) in byNamespace) {
            catalog.putAll(fetchCatalog(namespace, items.map { it.catalogItemId }))
        }
        val games = records.mapNotNull { record ->
            val item = catalog[record.catalogItemId]
            val title = item?.title?.takeIf { it.isNotBlank() }
                ?: record.appName.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            Game(
                id = "epic-" + record.catalogItemId.ifBlank { record.recordId },
                title = title,
                platforms = listOf(GamePlatform.EPIC),
                playtimeMinutes = 0,
                // Epic's launcher keeps playtime and achievements to itself; nothing here pretends
                // otherwise, so the rows say unknown rather than zero.
                playtimeKnown = false,
                recentPlaytimeKnown = false,
                lastPlayedLabel = "",
                lastPlayedEpochOrder = 0,
                coverUrl = item?.portraitUrl,
            )
        }
        lastDiagnostics = "Epic library: " + games.size + " games"
        games
    }

    private class Record(
        val recordId: String,
        val catalogItemId: String,
        val namespace: String,
        val appName: String,
    )

    private class CatalogItem(val title: String?, val portraitUrl: String?)

    private fun recordsOf(root: kotlinx.serialization.json.JsonElement): List<Record> {
        val array = when {
            root is JsonArray -> root
            else -> runCatching { root.jsonObject["records"]?.jsonArray }.getOrNull()
                ?: runCatching { root.jsonObject["response"]?.jsonObject?.get("records")?.jsonArray }
                    .getOrNull()
                ?: return emptyList()
        }
        return array.mapNotNull { element ->
            val obj = runCatching { element.jsonObject }.getOrNull() ?: return@mapNotNull null
            Record(
                recordId = obj["recordId"]?.jsonPrimitive?.content.orEmpty(),
                catalogItemId = obj["catalogItemId"]?.jsonPrimitive?.content.orEmpty(),
                namespace = obj["namespace"]?.jsonPrimitive?.content.orEmpty(),
                appName = obj["appName"]?.jsonPrimitive?.content.orEmpty(),
            )
        }
    }

    private suspend fun fetchCatalog(namespace: String, ids: List<String>): Map<String, CatalogItem> {
        if (namespace.isBlank() || ids.isEmpty()) return emptyMap()
        val answer = runCatching {
            client.get(CATALOG_PREFIX + namespace + "/bulk/items") {
                parameter("id", ids.joinToString(","))
                parameter("country", "US")
                parameter("locale", "en-US")
                parameter("includeMainGameDetails", "false")
            }
        }.getOrNull() ?: return emptyMap()
        val body = runCatching { answer.bodyAsText() }.getOrNull().orEmpty()
        val root = runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return emptyMap()
        val result = LinkedHashMap<String, CatalogItem>()
        for ((id, element) in root) {
            val item = runCatching { element.jsonObject }.getOrNull() ?: continue
            val title = item["title"]?.jsonPrimitive?.content
            val portrait = item["keyImages"]?.let { images ->
                runCatching {
                    images.jsonArray.firstOrNull { image ->
                        image.jsonObject["type"]?.jsonPrimitive?.content == "DieselGameBoxTall"
                    }?.jsonObject?.get("url")?.jsonPrimitive?.content
                }.getOrNull()
            }
            result[id] = CatalogItem(title, portrait)
        }
        return result
    }

    private companion object {
        const val TOKEN_URL =
            "https://account-public-service-prod.ol.epicgames.com/account/api/oauth/token"
        const val LIBRARY_URL =
            "https://library-service.live.use1a.on.epicgames.com/library/api/public/items"
        const val CATALOG_PREFIX =
            "https://catalog-public-service-prod06.ol.epicgames.com/catalog/api/shared/namespace/"
    }
}
