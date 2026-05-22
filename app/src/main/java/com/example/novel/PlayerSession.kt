package com.example.novel

/**
 * Менеджер стану ігрової сесії. Керує статитикою гравця, інвентарем предметів
 * та обчислює маршрути умовних переходів
 */
class PlayerSession {

    /** Внутрішні структури збереження стану (захищені від прямої неконтрольованої зміни ззовні) */
    private val stats = mutableMapOf<String, Int>()
    private val items = mutableSetOf<String>()

    /** Зберігає назву стату, який було змінено останнім. Використовується для вирішення нічиєї */
    var lastChangedStat: String? = null
        private set

    /** Повертає поточну кількість балів для конкретного стату */
    fun getStatScore(statName: String): Int = stats[statName] ?: 0

    /** Перевіряє, чи є предмет у фоновому інвентарі гравця */
    fun hasItem(itemName: String): Boolean = items.contains(itemName)

    /** Додає предмет до інвентарю гравця */
    fun addItem(itemName: String) {
        items.add(itemName)
    }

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
                        val finalStat = if (leaders.containsKey(lastChangedStat)) lastChangedStat else leaders.keys.first()
                        "${routes.prefix}$finalStat"
                    }
                }
            }
        }
    }
}