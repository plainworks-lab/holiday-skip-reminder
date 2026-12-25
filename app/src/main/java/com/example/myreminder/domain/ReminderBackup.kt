package com.example.myreminder.domain

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

data class ReminderBackup(
    val rule: CalendarAutoRule,
    val days: Map<LocalDate, DayKind>,
    val categories: List<Category>,
    val items: List<ReminderItem>,
    val pauses: List<Pause>? = emptyList()
) {
    fun encode(): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", 1)
        put("regularDaysOff", JSONArray(DayOfWeek.entries.filter(rule::includes).map { it.name }))
        put("useJapaneseHolidays", rule.includeHolidays)
        put("days", JSONArray(days.toSortedMap().map { (date, kind) ->
            JSONObject().put("date", date.toString()).put("kind", kind.name)
        }))
        put("categories", JSONArray(categories.map { category ->
            JSONObject().put("id", category.name).put("label", category.label).put("complete", category.repeats)
        }))
        pauses?.let { rows ->
            put("notificationPauses", JSONArray(rows.map { pause ->
                JSONObject().put("category", pause.category.name).put("start", pause.start.toString())
                    .put("end", pause.end.toString())
            }))
        }
        put("schedules", JSONArray(items.map { item ->
            JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("category", item.category.name)
                put("weekly", JSONObject().apply {
                    DayOfWeek.entries.forEach { day ->
                        put(day.name, JSONArray(item.weekly[day].orEmpty().map(LocalTime::toString)))
                    }
                })
                put("holiday", JSONArray(item.holidayTimes.map(LocalTime::toString)))
                item.commonTimes?.let { put("common", JSONArray(it.map(LocalTime::toString))) }
                put("repeatMinutes", item.repeatMinutes)
                put("enabled", item.enabled)
                put("sound", item.sound)
                put("vibrate", item.vibrate)
            }
        }))
    }.toString(2).also { require(it.length <= MAX_TEXT) }

    companion object {
        private const val FORMAT = "my-reminder-backup"
        const val MAX_TEXT = 250_000
        private val presets = Category.entries.map { it.name }.toSet()

        fun decode(raw: String): ReminderBackup {
            require(raw.length <= MAX_TEXT)
            val text = raw.trim().removePrefix("\uFEFF").trim()
            // Keep malformed, deeply nested clipboard input away from the platform parser.
            var depth = 0
            var inString = false
            var escaped = false
            for (char in text) {
                if (inString) {
                    if (escaped) escaped = false
                    else if (char == '\\') escaped = true
                    else if (char == '"') inString = false
                } else when (char) {
                    '"' -> inString = true
                    '{', '[' -> require(++depth <= 8)
                    '}', ']' -> require(--depth >= 0)
                    '\'' -> throw IllegalArgumentException()
                }
            }
            require(depth == 0 && !inString)
            val tokener = JSONTokener(text)
            val root = tokener.nextValue() as JSONObject
            require(tokener.nextClean() == 0.toChar())
            require(root.str("format") == FORMAT && root.get("version") == 1)

            val off = root.getJSONArray("regularDaysOff").list { DayOfWeek.valueOf(it as String) }
            require(off.distinct() == off)
            val mask = off.fold(0) { result, day -> result or (1 shl (day.value - 1)) }
            val rule = CalendarAutoRule(mask, root.bool("useJapaneseHolidays"))
            val days = root.getJSONArray("days").list {
                val j = it as JSONObject
                val date = LocalDate.parse(j.str("date"))
                require(date.year in 1..9998)
                date to DayKind.valueOf(j.str("kind"))
            }
            require(days.map { it.first }.distinct().size == days.size)
            val categories = root.getJSONArray("categories").list {
                val j = it as JSONObject
                val id = j.str("id")
                require(id in presets || (id.startsWith("custom_") && isUuid(id.removePrefix("custom_"))))
                val label = j.str("label")
                require(label.isNotBlank() && label == label.trim() && label.length <= 30)
                Category(id, label, j.bool("complete"))
            }
            val index = categories.associateBy { it.name }
            require(index.size == categories.size)
            require(categories.indices.all { i -> categories.take(i).none { it.label.equals(categories[i].label, true) } })
            val items = root.getJSONArray("schedules").list {
                val j = it as JSONObject
                val id = j.str("id")
                val title = j.str("title")
                require(isUuid(id) && title.length <= ReminderItem.MAX_TITLE_LENGTH)
                val week = j.getJSONObject("weekly")
                ReminderItem(id, title, index.getValue(j.str("category")),
                    DayOfWeek.entries.associateWith { day -> week.getJSONArray(day.name).times() },
                    j.getJSONArray("holiday").times(), j.get("repeatMinutes") as Int,
                    j.bool("enabled"), j.bool("sound"), j.bool("vibrate"),
                    if (j.has("common")) j.getJSONArray("common").times() else null)
            }
            require(items.map(ReminderItem::id).distinct().size == items.size)
            val pauses = if (root.has("notificationPauses")) root.getJSONArray("notificationPauses").list {
                val j = it as JSONObject
                val start = LocalDate.parse(j.str("start"))
                val end = LocalDate.parse(j.str("end"))
                require(start.year in 1..9998 && end.year in 1..9998)
                Pause(index.getValue(j.str("category")), start, end)
            } else null
            return ReminderBackup(rule, days.toMap(), categories, items, pauses)
        }

        private fun isUuid(text: String) = runCatching { UUID.fromString(text).toString() == text }.getOrDefault(false)
        private fun JSONObject.str(key: String) = get(key) as String
        private fun JSONObject.bool(key: String) = get(key) as Boolean
        private fun JSONArray.times() = list { LocalTime.parse(it as String) }
        private fun <T> JSONArray.list(read: (Any) -> T): List<T> = (0 until length()).map { read(get(it)) }
    }
}

data class BackupRestorePlan(
    val days: Map<LocalDate, DayKind>,
    val addCategories: List<Category>,
    val updatePresets: List<Category>,
    val items: List<ReminderItem>,
    val rule: CalendarAutoRule?,
    val alreadyPresent: Int,
    val conflicts: Int,
    private val previousRule: CalendarAutoRule?,
    val reactivateCategories: List<Category>,
    val pauses: List<Pause>,
    val olderBackupWithoutPauses: Boolean
) {
    val hasChanges get() = days.isNotEmpty() || addCategories.isNotEmpty() ||
        updatePresets.isNotEmpty() || reactivateCategories.isNotEmpty() || items.isNotEmpty() ||
        pauses.isNotEmpty() || rule != null

    companion object {
        fun prepare(
            incoming: ReminderBackup,
            current: ReminderBackup,
            archived: Set<String>,
            replaceRule: Boolean,
            unusedPresets: Set<String>,
            resetRestorable: Set<String> = emptySet()
        ): BackupRestorePlan {
            var already = 0
            var conflicts = 0
            val days = incoming.days.filter { (date, kind) ->
                when (current.days[date]) {
                    null -> true
                    kind -> { already++; false }
                    else -> { conflicts++; false }
                }
            }
            val categories = current.categories.associateBy { it.name }.toMutableMap()
            val available = mutableSetOf<String>()
            val additions = mutableListOf<Category>()
            val updates = mutableListOf<Category>()
            val reactivations = mutableListOf<Category>()
            for (category in incoming.categories) {
                val old = categories[category.name]
                val nameInUse = categories.values.any { it.name != category.name && it.label.equals(category.label, true) }
                when {
                    old == category -> already++
                    nameInUse -> { conflicts++; continue }
                    category.name in archived -> {
                        if (category.name !in resetRestorable) { conflicts++; continue }
                        reactivations.add(category)
                    }
                    old == null -> additions.add(category)
                    category.name in unusedPresets && old in Category.entries -> updates.add(category)
                    else -> { conflicts++; continue }
                }
                categories[category.name] = category
                available += category.name
            }
            val items = current.items.associateBy { it.id }.toMutableMap()
            val addedItems = mutableListOf<ReminderItem>()
            // Keep IDs for re-import and existing occurrence receipts. Ignore empty missing weekdays when comparing.
            fun normalized(item: ReminderItem) = item.copy(weekly = item.weekly.filterValues { it.isNotEmpty() })
            for (item in incoming.items) {
                val previous = items[item.id]
                when {
                    item.category.name !in available -> conflicts++
                    previous != null -> if (normalized(previous) == normalized(item)) already++ else conflicts++
                    else -> { addedItems.add(item); items[item.id] = item }
                }
            }
            val pausedRanges = current.pauses.orEmpty().map { Triple(it.category.name, it.start, it.end) }.toMutableSet()
            val pauses = incoming.pauses.orEmpty().filter { pause ->
                when {
                    pause.category.name !in available -> { conflicts++; false }
                    !pausedRanges.add(Triple(pause.category.name, pause.start, pause.end)) -> { already++; false }
                    else -> true
                }
            }
            return BackupRestorePlan(days, additions, updates, addedItems,
                incoming.rule.takeIf { replaceRule && it != current.rule }, already, conflicts,
                current.rule.takeIf { replaceRule && it != incoming.rule }, reactivations, pauses, incoming.pauses == null)
        }
    }
}
