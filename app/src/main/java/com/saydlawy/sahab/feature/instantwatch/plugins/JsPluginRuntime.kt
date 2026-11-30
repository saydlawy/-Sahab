package com.saydlawy.sahab.feature.instantwatch.plugins

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class JsPluginRuntime(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun execute(
        plugin: SahabJsPlugin,
        request: JsPluginSearchRequest,
        timeoutMs: Long = 20_000L,
    ): JsPluginExecutionResult {
        val baseUrl = plugin.normalizedBaseUrl()
        if (baseUrl.isBlank()) {
            return JsPluginExecutionResult(plugin.id, plugin.name, error = "لم يتم ضبط Base URL للإضافة")
        }
        val deferred = CompletableDeferred<Pair<String?, String?>>()
        var webView: WebView? = null
        try {
            withContext(Dispatchers.Main) {
                val wv = WebView(context.applicationContext)
                webView = wv
                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    allowFileAccess = false
                    allowContentAccess = false
                }
                wv.addJavascriptInterface(PluginBridge(deferred), "SahabHost")
                val ctxJson = buildContextJson(baseUrl, request)
                val html = buildSandboxHtml(plugin.scriptCode, ctxJson)
                wv.loadDataWithBaseURL(baseUrl, html, "text/html", "UTF-8", null)
            }

            val outcome = withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: return JsPluginExecutionResult(plugin.id, plugin.name, error = "انتهت مهلة تنفيذ الإضافة")

            val (rawResult, errorMsg) = outcome
            if (!errorMsg.isNullOrBlank()) {
                return JsPluginExecutionResult(plugin.id, plugin.name, error = errorMsg)
            }
            val matches = parseMatches(rawResult.orEmpty(), baseUrl)
            return JsPluginExecutionResult(plugin.id, plugin.name, matches = matches)
        } catch (t: Throwable) {
            return JsPluginExecutionResult(plugin.id, plugin.name, error = t.message ?: "خطأ غير متوقع")
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    webView?.stopLoading()
                    webView?.removeJavascriptInterface("SahabHost")
                    webView?.destroy()
                }
            }
        }
    }

    private inner class PluginBridge(
        private val deferred: CompletableDeferred<Pair<String?, String?>>,
    ) {
        @JavascriptInterface
        fun fetchSync(url: String, headersJson: String?): String {
            return runCatching {
                val builder = Request.Builder().url(url.trim())
                    .header("User-Agent", DEFAULT_UA)
                if (!headersJson.isNullOrBlank()) {
                    val obj = json.parseToJsonElement(headersJson).jsonObject
                    obj.forEach { (k, v) ->
                        v.jsonPrimitive.contentOrNull?.let { builder.header(k, it) }
                    }
                }
                httpClient.newCall(builder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val payload = JsonObject(
                        mapOf(
                            "ok" to JsonPrimitive(resp.isSuccessful),
                            "status" to JsonPrimitive(resp.code),
                            "url" to JsonPrimitive(resp.request.url.toString()),
                            "body" to JsonPrimitive(body),
                        ),
                    )
                    payload.toString()
                }
            }.getOrElse { err ->
                JsonObject(
                    mapOf(
                        "ok" to JsonPrimitive(false),
                        "status" to JsonPrimitive(0),
                        "url" to JsonPrimitive(url),
                        "body" to JsonPrimitive(""),
                        "error" to JsonPrimitive(err.message ?: "fetch_failed"),
                    ),
                ).toString()
            }
        }

        @JavascriptInterface
        fun resolve(resultJson: String) {
            deferred.complete(resultJson to null)
        }

        @JavascriptInterface
        fun reject(errorMessage: String) {
            deferred.complete(null to errorMessage)
        }
    }

    private fun buildContextJson(baseUrl: String, req: JsPluginSearchRequest): String {
        val map = buildMap<String, JsonPrimitive> {
            put("baseUrl", JsonPrimitive(baseUrl))
            put("title", JsonPrimitive(req.title))
            put("originalTitle", JsonPrimitive(req.originalTitle))
            put("arabicTitle", JsonPrimitive(req.arabicTitle))
            req.year?.let { put("year", JsonPrimitive(it)) }
            put("isTv", JsonPrimitive(req.isTv))
            req.season?.let { put("season", JsonPrimitive(it)) }
            req.episode?.let { put("episode", JsonPrimitive(it)) }
            req.tmdbId?.let { put("tmdbId", JsonPrimitive(it)) }
            req.imdbId?.let { put("imdbId", JsonPrimitive(it)) }
        }
        return JsonObject(map).toString()
    }

    private fun buildSandboxHtml(scriptCode: String, ctxJson: String): String {
        val safeScript = scriptCode.replace("</script>", "<\\/script>", ignoreCase = true)
        return """<!doctype html><html><head><meta charset="utf-8"></head><body>
<script>
const __ctx = $ctxJson;
__ctx.fetch = async function(url, headers) {
  const raw = SahabHost.fetchSync(String(url || ""), headers ? JSON.stringify(headers) : "");
  return JSON.parse(raw);
};
</script>
<script>
$safeScript
</script>
<script>
(async function() {
  try {
    const fn = (typeof search === "function")
      ? search
      : (globalThis.sahabPlugin && typeof globalThis.sahabPlugin.search === "function")
        ? globalThis.sahabPlugin.search
        : null;
    if (!fn) {
      SahabHost.reject("الإضافة لا تحتوي على دالة search(ctx)");
      return;
    }
    const out = await fn(__ctx);
    SahabHost.resolve(JSON.stringify(out === undefined ? [] : out));
  } catch (e) {
    SahabHost.reject(String(e && e.message ? e.message : e));
  }
})();
</script>
</body></html>"""
    }

    private fun parseMatches(rawJson: String, baseUrl: String): List<JsPluginMatchResult> {
        if (rawJson.isBlank()) return emptyList()
        val el = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val items = when (el) {
            is JsonPrimitive -> listOfNotNull(el.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                JsPluginMatchResult(watchUrl = resolveRelativeUrl(baseUrl, it), score = 1.0)
            })
            is JsonObject -> listOfNotNull(parseObjectMatch(el, baseUrl))
            is JsonArray -> el.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                        JsPluginMatchResult(watchUrl = resolveRelativeUrl(baseUrl, it), score = 0.8)
                    }
                    is JsonObject -> parseObjectMatch(item, baseUrl)
                    else -> null
                }
            }
        }
        return items.distinctBy { it.watchUrl }.sortedByDescending { it.score }
    }

    private fun parseObjectMatch(obj: JsonObject, baseUrl: String): JsPluginMatchResult? {
        val rawUrl = obj["watchUrl"]?.jsonPrimitive?.contentOrNull
            ?: obj["url"]?.jsonPrimitive?.contentOrNull
            ?: return null
        val url = resolveRelativeUrl(baseUrl, rawUrl)
        if (url.isBlank()) return null
        return JsPluginMatchResult(
            title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            watchUrl = url,
            year = obj["year"]?.jsonPrimitive?.intOrNull,
            score = obj["score"]?.jsonPrimitive?.doubleOrNull ?: 0.5,
            note = obj["note"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
    }

    private fun resolveRelativeUrl(baseUrl: String, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        val cleanBase = baseUrl.trimEnd('/')
        return if (trimmed.startsWith("/")) "$cleanBase$trimmed" else "$cleanBase/$trimmed"
    }

    companion object {
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        fun extractPluginMeta(scriptCode: String): Pair<String?, String?> {
            val name = Regex("""//\s*@name\s+(.+)""").find(scriptCode)?.groupValues?.getOrNull(1)?.trim()
            val version = Regex("""//\s*@version\s+(.+)""").find(scriptCode)?.groupValues?.getOrNull(1)?.trim()
            return name to version
        }
    }
}
