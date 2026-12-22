package com.kitv.music.data.store

import android.content.Context
import com.kitv.music.data.model.UserScript
import com.kitv.music.source.SourceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** Stores imported custom-source scripts and (re)loads enabled ones into [SourceManager]. */
class ScriptStore(private val context: Context, private val sourceManager: SourceManager) {
    private val store = JsonStore(
        File(context.filesDir, "scripts.json"),
        ListSerializer(UserScript.serializer()),
        emptyList(),
    )

    private val _scripts = MutableStateFlow<List<UserScript>>(emptyList())
    val scripts: StateFlow<List<UserScript>> = _scripts.asStateFlow()

    /** Load persisted scripts and start the enabled ones.
     *
     *  Debug-only bundled dual source (2026-12-22, TT 拍板): 主源栖弦 + 备源星尘，
     *  脚本在 src/debug/assets/script/{Qixian,Xingchen}.js（KITV-AES 加密，内存解密、
     *  明文不写回磁盘），release 包里没有、也不自动导入，正式版用户自己手动导源。
     *  首次启动或老用户升级时种一次（marker 文件记着，种过不再补）：双源排在列表
     *  最前面，SourceManager 按列表顺序逐个试、主源取流失败自动切备源；旧内置
     *  Ki.js（author "hello world" / "KITV | 安妮 | 星海"）在迁移时移除；用户自己
     *  粘贴导入的源一律不动——同名同作者的已有副本原样保留（含启用状态），
     *  不被包内版覆盖。之后用户删掉/禁用双源也不会被重新种回来。 */
    suspend fun loadAll() {
        val list = withContext(Dispatchers.IO) { store.load() }
        _scripts.value = list
        val debuggable = (context.applicationInfo.flags and
            android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val marker = File(context.filesDir, BUNDLED_DUAL_MARKER)
        val effective = if (debuggable && !marker.exists()) {
            runCatching { ensureBundledDual(list, marker) }.getOrElse {
                android.util.Log.w("ScriptStore", "bundled dual-source seed failed", it)
                list
            }
        } else {
            list
        }
        effective.filter { it.enabled }.forEach { sourceManager.load(it) }
    }

    /** 种内置双源（只跑一次，见 [loadAll]）：栖弦在前、星尘在后，其余用户源
     *  按原顺序跟在后面；旧内置 Ki.js 移除。落盘成功后才写 marker，
     *  中途失败下次启动重试（本函数幂等）。 */
    private suspend fun ensureBundledDual(list: List<UserScript>, marker: File): List<UserScript> {
        val bundled = BUNDLED_ASSETS.map { path ->
            val raw = context.assets.open(path).bufferedReader().use { it.readText() }
            val text = KitvAes.decryptIfPrefixed(raw)
            val meta = parseHeader(text)
            UserScript(
                name = meta["name"] ?: "未命名脚本",
                description = meta["description"] ?: "",
                version = meta["version"] ?: "",
                author = meta["author"] ?: "",
                homepage = meta["homepage"] ?: "",
                rawScript = text,
                enabled = true,
            )
        }
        val bundledKeys = bundled.map { it.name to it.author }.toSet()
        // 用户自己导过的同名同作者副本原样保留，不覆盖、不改启用状态。
        val existing = list.filter { (it.name to it.author) in bundledKeys }
            .associateBy { it.name to it.author }
        val front = bundled.map { existing[it.name to it.author] ?: it }
        val others = list.filter {
            it.author != "hello world" && it.author != "KITV | 安妮 | 星海" &&
                (it.name to it.author) !in bundledKeys
        }
        val updated = front + others
        _scripts.value = updated
        persist()
        withContext(Dispatchers.IO) { marker.writeText("1") }
        android.util.Log.i(
            "ScriptStore",
            "bundled dual source seeded: ${front.joinToString { it.name }}",
        )
        return updated
    }

    /** Result of [import]: [replaced] is the older copy of the same script (same name + author)
     *  that this import updated in place, or null when it was added as a new source. */
    data class Imported(val script: UserScript, val replaced: UserScript?) {
        val message: String
            get() = if (replaced == null) "已添加音源：${script.name}"
            else "已更新音源：${script.name}（替换了同名旧版本${replaced.version.takeIf { it.isNotBlank() }?.let { " v$it" } ?: ""}）"
    }

    /**
     * Import a raw script: parse its header, load it, persist. Several sources can coexist; only
     * a script with the same name AND author counts as a new version of an existing one and
     * replaces it (keeping its place in the list). The old runtime is unloaded — previously it
     * stayed loaded in [SourceManager] invisibly — and same-named scripts by different authors
     * are kept side by side instead of silently overwriting each other.
     */
    suspend fun import(raw: String): Result<Imported> {
        // 加密版（KITV-AES: 开头）先在内存里解出来再导入；明文按原样走。
        // 内置源调用前已解过一次，decryptIfPrefixed 对无前缀明文原样返回，重复调安全。
        val text = KitvAes.decryptIfPrefixed(raw)
        val meta = parseHeader(text)
        val script = UserScript(
            name = meta["name"] ?: "未命名脚本",
            description = meta["description"] ?: "",
            version = meta["version"] ?: "",
            author = meta["author"] ?: "",
            homepage = meta["homepage"] ?: "",
            rawScript = text,
            enabled = true,
        )
        val old = _scripts.value.firstOrNull { it.name == script.name && it.author == script.author }
        val result = sourceManager.load(script)
        return result.fold(
            onSuccess = {
                if (old != null) {
                    sourceManager.unload(old.id)
                    _scripts.value = _scripts.value.map { if (it.id == old.id) script else it }
                } else {
                    _scripts.value = _scripts.value + script
                }
                persist()
                Result.success(Imported(script, old))
            },
            onFailure = { Result.failure(it) },
        )
    }

    suspend fun setEnabled(id: String, enabled: Boolean) {
        val script = _scripts.value.firstOrNull { it.id == id } ?: return
        _scripts.value = _scripts.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        if (enabled) sourceManager.load(script.copy(enabled = true)) else sourceManager.unload(id)
        persist()
    }

    suspend fun remove(id: String) {
        sourceManager.unload(id)
        _scripts.value = _scripts.value.filter { it.id != id }
        persist()
    }

    private suspend fun persist() = withContext(Dispatchers.IO) { store.save(_scripts.value) }

    companion object {
        /** 内置双源脚本（顺序即优先级：栖弦主源、星尘备源），只在 debug 包里。 */
        private val BUNDLED_ASSETS = listOf("script/Qixian.js", "script/Xingchen.js")

        /** 双源已种过的标记文件；以后换内置源时改名触发重新迁移。 */
        private const val BUNDLED_DUAL_MARKER = "bundled-dual-v1.done"

        private val headerBlock = Regex("""/\*[\s\S]*?\*/""")
        private val tagLine = Regex("""@(\w+)\s+(.+)""")

        /** Parse the leading KDoc-style header of an lx v4 script (@name / @version / etc). */
        fun parseHeader(raw: String): Map<String, String> {
            val block = headerBlock.find(raw)?.value ?: return emptyMap()
            val out = mutableMapOf<String, String>()
            tagLine.findAll(block).forEach { m ->
                out[m.groupValues[1].lowercase()] = m.groupValues[2].trim().removeSuffix("*").trim()
            }
            return out
        }
    }
}
