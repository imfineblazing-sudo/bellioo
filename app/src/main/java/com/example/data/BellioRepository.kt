package com.example.data

import com.example.model.BellPeriod
import com.example.model.BellioConfig
import com.example.model.BellioSettingsDoc
import com.example.model.LessonSlot
import com.example.model.ReminderItem
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BellioRepository(
    private val db: FirebaseFirestore,
    private val cache: LocalConfigCache,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeSettings(userId: String): Flow<BellioSettingsDoc?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docPath = "users/$userId/settings/$SETTINGS_DOC_ID"
        emitAll(
            db.collection("users").document(userId)
                .collection("settings").document(SETTINGS_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        BellioSettingsDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                    }
                    throw error
                }
        )
    }

    fun observeReminders(userId: String): Flow<List<ReminderItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val colPath = "users/$userId/reminders"
        emitAll(
            db.collection("users").document(userId)
                .collection("reminders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ReminderItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.time }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colPath)
                    }
                    throw error
                }
        )
    }

    suspend fun seedDefaultsIfMissing(userId: String): Result<Unit> {
        val docPath = "users/$userId/settings/$SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }

            val settingsRef = db.collection("users").document(uid)
                .collection("settings").document(SETTINGS_DOC_ID)
            val snap = settingsRef.get().await()
            if (!snap.exists()) {
                val defaults = BellioConfig.DEFAULT
                settingsRef.set(buildSettingsCreatePayload(uid, defaults)).await()

                val remCol = db.collection("users").document(uid).collection("reminders")
                val existingRems = remCol.get().await()
                if (existingRems.isEmpty) {
                    BellioConfig.defaultReminders(uid).forEach { rem ->
                        val cleanId = sanitizeId(rem.id)
                        remCol.document(cleanId).set(buildReminderCreatePayload(uid, rem)).await()
                    }
                }
                cache.save(defaults)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveFullConfig(
        userId: String,
        config: BellioConfig,
        settingsCreatedAt: Timestamp?,
        previousReminders: List<ReminderItem>
    ): Result<Unit> {
        val normalized = config.normalized()
        val settingsPath = "users/$userId/settings/$SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }

            val settingsRef = db.collection("users").document(uid)
                .collection("settings").document(SETTINGS_DOC_ID)

            if (settingsCreatedAt == null) {
                settingsRef.set(buildSettingsCreatePayload(uid, normalized)).await()
            } else {
                settingsRef.update(buildSettingsUpdatePayload(normalized)).await()
            }

            val remCol = db.collection("users").document(uid).collection("reminders")
            val prevById = previousReminders.associateBy { it.id }
            val nextIds = normalized.reminders.map { sanitizeId(it.id) }.toSet()

            for (old in previousReminders) {
                val oldId = sanitizeId(old.id)
                if (oldId !in nextIds) {
                    remCol.document(oldId).delete().await()
                }
            }

            for (rem in normalized.reminders) {
                val docId = sanitizeId(rem.id)
                val existing = prevById[rem.id] ?: prevById[docId]
                val ref = remCol.document(docId)
                if (existing?.createdAt == null) {
                    ref.set(buildReminderCreatePayload(uid, rem)).await()
                } else {
                    ref.update(buildReminderUpdatePayload(rem)).await()
                }
            }

            cache.save(normalized)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, settingsPath)
            Result.failure(e)
        }
    }

    suspend fun updateLocalCache(config: BellioConfig) {
        cache.save(config)
    }

    fun toDomainConfig(
        settings: BellioSettingsDoc?,
        reminders: List<ReminderItem>
    ): BellioConfig {
        if (settings == null) {
            return BellioConfig.DEFAULT.copy(
                reminders = if (reminders.isNotEmpty()) reminders else BellioConfig.defaultReminders()
            )
        }

        val parsedBells = settings.bells.mapNotNull { m ->
            val s = m["start"] as? String ?: return@mapNotNull null
            val e = m["end"] as? String ?: return@mapNotNull null
            BellPeriod(s, e)
        }.ifEmpty { BellioConfig.defaultBells() }

        val parsedSubjects = linkedMapOf<String, String>().apply {
            putAll(BellioConfig.defaultSubjects())
            settings.subjects.forEach { (k, v) ->
                val emoji = v as? String
                if (!emoji.isNullOrBlank()) {
                    put(k, emoji)
                }
            }
        }

        val slotMap = settings.slots.mapNotNull { m ->
            val dayIdx = (m["dayIndex"] as? Number)?.toInt() ?: return@mapNotNull null
            val periodIdx = (m["periodIndex"] as? Number)?.toInt() ?: return@mapNotNull null
            val subj = (m["subject"] as? String) ?: ""
            val room = (m["room"] as? String) ?: ""
            if (dayIdx in 0..4 && periodIdx in 0 until parsedBells.size) {
                LessonSlot(dayIdx, periodIdx, subj, room)
            } else null
        }.associateBy { it.dayIndex to it.periodIndex }

        val week = List(5) { dayIdx ->
            List(parsedBells.size) { periodIdx ->
                slotMap[dayIdx to periodIdx] ?: LessonSlot(dayIdx, periodIdx, "", "")
            }
        }

        return BellioConfig(
            lang = settings.lang,
            theme = settings.theme,
            bells = parsedBells,
            subjects = parsedSubjects,
            week = week,
            reminders = reminders
        ).normalized()
    }

    private fun buildSettingsCreatePayload(uid: String, cfg: BellioConfig): Map<String, Any> {
        return mapOf(
            "userId" to uid,
            "lang" to cfg.lang,
            "theme" to cfg.theme,
            "bells" to cfg.bells.map { mapOf("start" to it.start, "end" to it.end) },
            "subjects" to cfg.subjects.entries.take(100).associate { it.key to it.value },
            "slots" to cfg.week.flatten().take(105).map { slot ->
                mapOf(
                    "dayIndex" to slot.dayIndex.toLong(),
                    "periodIndex" to slot.periodIndex.toLong(),
                    "subject" to slot.subject,
                    "room" to slot.room
                )
            },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun buildSettingsUpdatePayload(cfg: BellioConfig): Map<String, Any> {
        return mapOf(
            "lang" to cfg.lang,
            "theme" to cfg.theme,
            "bells" to cfg.bells.map { mapOf("start" to it.start, "end" to it.end) },
            "subjects" to cfg.subjects.entries.take(100).associate { it.key to it.value },
            "slots" to cfg.week.flatten().take(105).map { slot ->
                mapOf(
                    "dayIndex" to slot.dayIndex.toLong(),
                    "periodIndex" to slot.periodIndex.toLong(),
                    "subject" to slot.subject,
                    "room" to slot.room
                )
            },
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun buildReminderCreatePayload(uid: String, rem: ReminderItem): Map<String, Any> {
        return mapOf(
            "userId" to uid,
            "title" to rem.title.trim().ifBlank { "Reminder" }.take(100),
            "emoji" to rem.emoji.trim().ifBlank { "🔔" }.take(16),
            "time" to rem.time,
            "days" to rem.days.distinct().filter { it in 0L..6L }.take(7),
            "enabled" to rem.enabled,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun buildReminderUpdatePayload(rem: ReminderItem): Map<String, Any> {
        return mapOf(
            "title" to rem.title.trim().ifBlank { "Reminder" }.take(100),
            "emoji" to rem.emoji.trim().ifBlank { "🔔" }.take(16),
            "time" to rem.time,
            "days" to rem.days.distinct().filter { it in 0L..6L }.take(7),
            "enabled" to rem.enabled,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return cleaned.ifBlank { "item_${System.currentTimeMillis()}" }.take(120)
    }

    companion object {
        const val SETTINGS_DOC_ID = "bellio"
    }
}
