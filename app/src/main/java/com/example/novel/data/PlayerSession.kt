package com.example.novel.data

/**
 * Менеджер стану ігрової сесії. Керує статитикою гравця, інвентарем предметів
 * та обчислює маршрути умовних переходів
 */
class PlayerSession {
    /** Внутрішні структури збереження стану (захищені від прямої неконтрольованої зміни ззовні) */
    private val stats = mutableMapOf<String, Int>()
    private val items = mutableSetOf<String>()
    private val relationships = mutableMapOf<String, Int>()

    /** Зберігає назву стату, який було змінено останнім. Використовується для вирішення нічиєї */
    private var lastChangedStat: String? = null

    /** Повертає поточну кількість балів для конкретного стату */
    fun getStatScore(statName: String): Int = stats[statName] ?: 0
    /** Перевіряє, чи є предмет у фоновому інвентарі гравця */
    fun hasItem(itemName: String): Boolean = items.contains(itemName)
    /** Додає предмет до інвентарю гравця */
    fun addItem(itemName: String) { items.add(itemName) }
    /** Видаляє предмет з інвентарю гравця після його використання. */
    fun removeItem(itemName: String) { items.remove(itemName) }

    /**
     * Оновлює значення статів на основі переданої мапи змін
     * Записує назву останнього модифікованого стату
     */
    fun applyStatChanges(changes: Map<String, Int>) {
        changes.forEach { (statName, valChange) ->
            if (valChange != 0) {
                stats[statName] = getStatScore(statName) + valChange
                lastChangedStat = statName
            }
        }
    }

    /** Нараховує або віднімає бали стосунків із компаньйонами */
    fun applyRelationshipChanges(changes: Map<String, Int>) {
        changes.forEach { (charId, valChange) ->
            relationships[charId] = getRelationshipScore(charId) + valChange
        }
    }

    /**
     * Обчислює id наступної сцени на основі поточних балів і порогів статів.
     *
     * Логіка:
     * 1. Збираємо стати що досягли passingScore → "кваліфіковані"
     * 2. Жоден не досяг → defaultSceneId
     * 3. Один досяг → "{prefix}{statId}"
     * 4. Кілька → беремо з найбільшим балом
     * 5. Нічия → balanceSceneId (якщо hasBalanceEnding) або lastChangedStat
     */
    fun calculateTargetScene(routes: ConditionalRoute, settings: StorySettings): String {
        val passingMap = settings.stats.associate { it.id to it.passingScore }

        val qualifiedStats = stats.filter { (statId, score) ->
            score >= (passingMap[statId] ?: Int.MAX_VALUE)
        }

        return when {
            qualifiedStats.isEmpty() -> routes.defaultSceneId

            qualifiedStats.size == 1 -> "${routes.prefix}${qualifiedStats.keys.first()}"

            else -> {
                val maxScore = qualifiedStats.maxOf { it.value }
                val leaders = qualifiedStats.filter { it.value == maxScore }

                if (leaders.size == 1) {
                    "${routes.prefix}${leaders.keys.first()}"
                } else {
                    if (settings.hasBalanceEnding && routes.balanceSceneId != null) {
                        routes.balanceSceneId
                    } else {
                        val finalStat = if (leaders.containsKey(lastChangedStat))
                            lastChangedStat else leaders.keys.first()
                        "${routes.prefix}$finalStat"
                    }
                }
            }
        }
    }

    /**
     * Обчислює наступну сцену на основі рівня стосунків із конкретним компаньйоном.
     */
    fun calculateCompanionScene(routes: ConditionalRoute, settings: StorySettings, companionId: String): String {
        val currentScore = getRelationshipScore(companionId)
        val required = settings.stats.find { it.id == companionId }?.passingScore ?: 0
        return if (currentScore >= required) "${routes.prefix}$companionId"
        else routes.defaultSceneId
    }

    /**
     * Повертає ID стату, який наразі лідирує (має найбільше балів) — це і є "поточний шлях" гравця.
     * При нічиї між кількома статами використовує lastChangedStat (останній змінений).
     * Повертає null якщо жоден стат ще не набраний (всі по 0 або stats порожній).
     */
    fun getLeadingStatId(): String? {
        if (stats.isEmpty()) return null
        val maxScore = stats.maxOf { it.value }
        if (maxScore <= 0) return null
        val leaders = stats.filter { it.value == maxScore }
        return if (leaders.size == 1) {
            leaders.keys.first()
        } else {
            lastChangedStat?.takeIf { leaders.containsKey(it) } ?: leaders.keys.first()
        }
    }

    /**
     * Повертає копію всіх статів гравця.
     */
    fun getAllStats(): Map<String, Int> { return stats.toMap() }
    /**
     * Повертає список усіх предметів гравця.
     */
    fun getAllItems(): List<String> { return items.toList() }
    /**
     * Повертає копію всіх стосунків.
     */
    fun getAllRelationships(): Map<String, Int> { return relationships.toMap() }
    /** Повертає рівень стосунків із конкретним персонажем */
    private fun getRelationshipScore(characterId: String): Int = relationships[characterId] ?: 0

    /**
     * Повністю відновлює стан сесії із save-файлу.
     */
    fun restoreSession(restoredStats: Map<String, Int>, restoredItems: List<String>, restoredRelationships: Map<String, Int>) {
        stats.clear()
        stats.putAll(restoredStats)

        items.clear()
        items.addAll(restoredItems)

        relationships.clear()
        relationships.putAll(restoredRelationships)
    }
}