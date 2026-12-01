package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BellPeriod
import com.example.model.BellioConfig
import com.example.model.LessonSlot
import com.example.model.ReminderItem
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.bellioDataStore by preferencesDataStore(name = "bellio_widget_cache")

class LocalConfigCache(private val context: Context) {
    private val keyConfigJson = stringPreferencesKey("bellio_config_json")

    suspend fun save(config: BellioConfig) {
        val normalized = config.normalized()
        val json = encode(normalized).toString()
        context.bellioDataStore.edit { prefs ->
            prefs[keyConfigJson] = json
        }
    }

    suspend fun load(): BellioConfig {
        return try {
            val raw = context.bellioDataStore.data.first()[keyConfigJson]
            if (raw.isNullOrBlank()) BellioConfig.DEFAULT
            else decode(JSONObject(raw)).normalized()
        } catch (_: Exception) {
            BellioConfig.DEFAULT
        }
    }

    private fun encode(cfg: BellioConfig): JSONObject {
        val root = JSONObject()
        root.put("lang", cfg.lang)
        root.put("theme", cfg.theme)

        val bellsArr = JSONArray()
        cfg.bells.forEach { b ->
            bellsArr.put(JSONObject().apply {
                put("start", b.start)
                put("end", b.end)
            })
        }
        root.put("bells", bellsArr)

        val subjObj = JSONObject()
        cfg.subjects.forEach { (k, v) -> subjObj.put(k, v) }
        root.put("subjects", subjObj)

        val weekArr = JSONArray()
        cfg.week.forEach { daySlots ->
            val dayArr = JSONArray()
            daySlots.forEach { slot ->
                dayArr.put(JSONObject().apply {
                    put("dayIndex", slot.dayIndex)
                    put("periodIndex", slot.periodIndex)
                    put("subject", slot.subject)
                    put("room", slot.room)
                })
            }
            weekArr.put(dayArr)
        }
        root.put("week", weekArr)

        val remArr = JSONArray()
        cfg.reminders.forEach { r ->
            remArr.put(JSONObject().apply {
                put("id", r.id)
                put("userId", r.userId)
                put("title", r.title)
                put("emoji", r.emoji)
                put("time", r.time)
                put("enabled", r.enabled)
                val daysArr = JSONArray()
                r.days.forEach { daysArr.put(it) }
                put("days", daysArr)
            })
        }
        root.put("reminders", remArr)
        return root
    }

    private fun decode(root: JSONObject): BellioConfig {
        val lang = root.optString("lang", "uk")
        val theme = root.optString("theme", "orange")

        val bells = mutableListOf<BellPeriod>()
        val bellsArr = root.optJSONArray("bells")
        if (bellsArr != null) {
            for (i in 0 until bellsArr.length()) {
                val obj = bellsArr.optJSONObject(i) ?: continue
                bells.add(
                    BellPeriod(
                        start = obj.optString("start", "08:00"),
                        end = obj.optString("end", "08:45")
                    )
                )
            }
        }

        val subjects = linkedMapOf<String, String>()
        val subjObj = root.optJSONObject("subjects")
        if (subjObj != null) {
            val keys = subjObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                subjects[k] = subjObj.optString(k, "📘")
            }
        }

        val week = mutableListOf<List<LessonSlot>>()
        val weekArr = root.optJSONArray("week")
        if (weekArr != null) {
            for (d in 0 until weekArr.length()) {
                val dayArr = weekArr.optJSONArray(d)
                val daySlots = mutableListOf<LessonSlot>()
                if (dayArr != null) {
                    for (p in 0 until dayArr.length()) {
                        val obj = dayArr.optJSONObject(p) ?: continue
                        daySlots.add(
                            LessonSlot(
                                dayIndex = obj.optInt("dayIndex", d),
                                periodIndex = obj.optInt("periodIndex", p),
                                subject = obj.optString("subject", ""),
                                room = obj.optString("room", "")
                            )
                        )
                    }
                }
                week.add(daySlots)
            }
        }

        val reminders = mutableListOf<ReminderItem>()
        val remArr = root.optJSONArray("reminders")
        if (remArr != null) {
            for (i in 0 until remArr.length()) {
                val obj = remArr.optJSONObject(i) ?: continue
                val daysArr = obj.optJSONArray("days")
                val days = mutableListOf<Long>()
                if (daysArr != null) {
                    for (j in 0 until daysArr.length()) {
                        days.add(daysArr.optLong(j))
                    }
                }
                reminders.add(
                    ReminderItem(
                        id = obj.optString("id", "rem_$i"),
                        userId = obj.optString("userId", ""),
                        title = obj.optString("title", "Reminder"),
                        emoji = obj.optString("emoji", "🔔"),
                        time = obj.optString("time", "08:00"),
                        days = days,
                        enabled = obj.optBoolean("enabled", true)
                    )
                )
            }
        }

        return BellioConfig(
            lang = lang,
            theme = theme,
            bells = bells.ifEmpty { BellioConfig.defaultBells() },
            subjects = subjects.ifEmpty { BellioConfig.defaultSubjects() },
            week = if (week.size == 5) week else BellioConfig.defaultWeek(),
            reminders = reminders
        )
    }
}
