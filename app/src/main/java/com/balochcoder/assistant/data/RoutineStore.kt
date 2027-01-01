package com.balochcoder.assistant.data

import android.content.Context
import com.balochcoder.assistant.domain.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/** Small bounded local catalog, separate from existing planner schema. */
class RoutineStore(context: Context) {
    private val binding = "${context.packageName}:routines:v2".toByteArray(Charsets.UTF_8)
    private val prefs = context.applicationContext.getSharedPreferences("jarvis_routines_v1", Context.MODE_PRIVATE)
    companion object { private val lock = Any(); private const val RECORD = "custom_routines"; private const val ALIAS = "baloch_jarvis_routines_aes_v2" }

    fun custom(): List<RoutineDefinition> = synchronized(lock) {
        val record = prefs.getString(RECORD, null) ?: return@synchronized emptyList()
        val encrypted = record.startsWith("v2:")
        require(record.length <= 150_000)
        val raw = if (encrypted) {
            val plain=ArchiveCipher.decrypt(Base64.getDecoder().decode(record.substring(3)),PersonalDataKey.get(ALIAS,false),binding)
            try { String(plain,Charsets.UTF_8) } finally { plain.fill(0) }
        } else record
        require(raw.length <= 100_000) { "Routine storage is unavailable." }
        val json = JSONArray(raw)
        require(json.length() <= RoutinePolicy.MAX_CUSTOM)
        (0 until json.length()).map { i ->
            val item = json.getJSONObject(i); val a = item.getJSONArray("commands")
            require(a.length() in 1..RoutinePolicy.MAX_STEPS)
            RoutineDefinition(item.getString("name"), (0 until a.length()).map(a::getString)).also {
                require(RoutinePolicy.validate(it) is RoutineResolution.Ready)
            }
        }.also { list ->
            val keys = list.map { RoutinePolicy.key(it.name) }
            require(keys.distinct().size == keys.size)
            require(keys.none { key -> RoutinePolicy.builtIns.any { RoutinePolicy.key(it.name) == key } })
            if(!encrypted)write(list)
        }
    }

    fun all(): List<RoutineDefinition> = RoutinePolicy.builtIns + custom()

    fun save(definition: RoutineDefinition, replacing: String? = null) = synchronized(lock) {
        val value = RoutineDefinition(RoutinePolicy.cleanName(definition.name), definition.commands.map(String::trim))
        val parsed = RoutinePolicy.validate(value)
        require(parsed is RoutineResolution.Ready) { (parsed as RoutineResolution.Invalid).message }
        val key = RoutinePolicy.key(value.name)
        require(RoutinePolicy.builtIns.none { RoutinePolicy.key(it.name) == key }) { "That name belongs to a built-in routine." }
        val existing = custom().toMutableList()
        if (replacing != null) {
            val i = existing.indexOfFirst { RoutinePolicy.key(it.name) == RoutinePolicy.key(replacing) }
            require(i >= 0) { "Routine no longer exists." }
            existing.removeAt(i)
        }
        require(existing.none { RoutinePolicy.key(it.name) == key }) { "A routine with this name already exists." }
        require(existing.size < RoutinePolicy.MAX_CUSTOM) { "Maximum ${RoutinePolicy.MAX_CUSTOM} custom routines." }
        existing.add(value)
        write(existing)
    }

    fun remove(name: String) = synchronized(lock) { write(custom().filterNot { RoutinePolicy.key(it.name) == RoutinePolicy.key(name) }) }

    private fun write(values: List<RoutineDefinition>) {
        val json = JSONArray()
        values.forEach { json.put(JSONObject().put("name", it.name).put("commands", JSONArray(it.commands))) }
        val key = PersonalDataKey.get(ALIAS, !prefs.getString(RECORD,"").orEmpty().startsWith("v2:"))
        val plain=json.toString().toByteArray(Charsets.UTF_8)
        val record=try { "v2:"+Base64.getEncoder().encodeToString(ArchiveCipher.encrypt(plain,key,binding)) } finally { plain.fill(0) }
        check(prefs.edit().putString(RECORD, record).commit()) { "Could not save routines." }
    }
}
