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

    /** Повертає рівень стосунків із конкретним персонажем */
    private fun getRelationshipScore(characterId: String): Int = relationships[characterId] ?: 0

    /** Нараховує або віднімає бали стосунків із компаньйонами */
    fun applyRelationshipChanges(changes: Map<String, Int>) {
        changes.forEach { (charId, valChange) ->
            relationships[charId] = getRelationshipScore(charId) + valChange
        }
    }

    /**
     * Обчислює ідентифікатор наступної сцени на основі поточних балів гравця та порогів історії
     * Реалізує логіку пріоритету лідера, драматичної нічиєї (балансу) та дефолтного результату
     */
    fun calculateTargetScene(routes: ConditionalRoute, settings: StorySettings): String {
        /** Відбираємо тільки ті стати, які набрали необхідну кількість балів для проходу */
        val qualifiedStats = stats.filter { (statName, score) ->
            score >= (settings.passingScores[statName] ?: 0)
        }

        return when {
            /** Випадок 1: Жоден стат не подолав поріг */
            qualifiedStats.isEmpty() -> routes.defaultSceneId

            /** Випадок 2: Тільки один стат виявився успішним */
            qualifiedStats.size == 1 -> "${routes.prefix}${qualifiedStats.keys.first()}"

            /** Випадок 3: Конкуренція кількох успішних статів */
            else -> {
                val maxScore = qualifiedStats.maxOf { it.value }
                val leaders = qualifiedStats.filter { it.value == maxScore }

                if (leaders.size == 1) {
                    /** Є один чіткий лідер за кількістю балів */
                    "${routes.prefix}${leaders.keys.first()}"
                } else {
                    /** Випадок 4: Нічия між лідерами. Перевірка наявності фіналу балансу */
                    if (settings.hasBalanceEnding && routes.balanceSceneId != null) {
                        routes.balanceSceneId
                    } else {
                        /** Якщо баланс не передбачено, перемагає той стат, який змінився останнім */
                        val finalStat =
                            if (leaders.containsKey(lastChangedStat)) lastChangedStat else leaders.keys.first()
                        "${routes.prefix}$finalStat"
                    }
                }
            }
        }
    }

    /**
     * Обчислює наступну сцену на основі рівня стосунків з конкретним компаньйоном.
     * Ігнорує поточні стати гравця.
     */
    fun calculateCompanionScene(routes: ConditionalRoute, settings: StorySettings, companionId: String): String {
        val currentScore = getRelationshipScore(companionId)
        val requiredThreshold = settings.passingScores[companionId] ?: 0

        return if (currentScore >= requiredThreshold) {
            "${routes.prefix}$companionId"
        } else {
            routes.defaultSceneId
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

    /**
     * Повністю відновлює стан сесії із save-файлу.
     */
    fun restoreSession(
        restoredStats: Map<String, Int>,
        restoredItems: List<String>,
        restoredRelationships: Map<String, Int>
    ) {
        stats.clear()
        stats.putAll(restoredStats)

        items.clear()
        items.addAll(restoredItems)

        relationships.clear()
        relationships.putAll(restoredRelationships)
    }
}