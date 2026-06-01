package com.example.novel.data

/** Базова інформація про історію для відображення у головному меню */
data class Story(
    val id: String,
    val title: String,
    val description: String,
    val coverImageName: String
)

/** Кореневий контейнер для stories_list.json */
data class StoriesList(val stories: List<Story>)

/**
 * Типи персонажів:
 * - MC — головний герой (керується гравцем, спрайт праворуч, у статах не відображається)
 * - COMPANION — компаньйон (стосунки з ним впливають на фінали та варіативні сцени)
 * - NPC — другорядний персонаж (без системи стосунків)
 */
enum class CharacterType { MC, COMPANION, NPC }

/** Персонаж у конкретній історії */
data class Character(
    val id: String,
    val name: String,
    val type: CharacterType,
    val imageName: String
)

/** Один стат історії. */
data class StoryStat(
    val id: String,
    val displayName: String,
    val passingScore: Int,
    val imageName: String? = null
)

/** Предмет гравця. */
data class Item(
    val id: String,
    val displayName: String,
    val imageName: String
)

/**
 * Один рядок тексту в діалозі.
 * characterId == null → авторський текст (нарратор), ім'я не відображається.
 */
data class DialogueLine(
    val characterId: String?,
    val text: String
)

/**
 * Варіант вибору гравця.
 *
 * Де використовується:
 * - Вибір в середині сцени (nextDialogueIndex != null) → переходить до наступного діалогу цієї ж сцени
 * - Вибір в кінці сцени (nextSceneId != null) → відкриває іншу сцену
 * - Автоматичний перехід (text == "") → гравець не бачить кнопку, перехід відбувається сам
 *
 * Умови доступності кнопки:
 * - requiredStatId / requiredStatValue → кнопка сіра якщо стат нижче порогу
 * - requiredItemId → кнопка сіра якщо предмета нема
 *
 * Нагороди після вибору:
 * - statChanges → змінює бали статів (може бути від'ємним)
 * - relationshipChanges → змінює стосунки з компаньйонами
 * - awardItemId → гравець отримує предмет (з'являється popup)
 *
 * Для фінальних сцен де наступна сцена вираховується зі статів:
 * - conditionalRoute → динамічний маршрут (nextSceneId в цьому випадку ігнорується)
 */
data class Choice(
    val text: String,

    // Куди переходити після вибору
    val nextDialogueIndex: Int? = null,
    val nextSceneId: String? = null,

    // Зміни стану гравця
    val statChanges: Map<String, Int>? = null,
    val relationshipChanges: Map<String, Int>? = null,
    val awardItemId: String? = null,

    // Умови доступності
    val requiredStatId: String? = null,
    val requiredStatValue: Int? = null,
    val requiredItemId: String? = null,

    // Для фінальних сцен — динамічний маршрут
    val conditionalRoute: ConditionalRoute? = null
)

/**
 * Один "блок" діалогу в сцені.
 * Складається з одного або кількох рядків тексту (lines), після яких
 * гравцю можуть запропонувати варіанти вибору (choices).
 *
 * choices може бути порожнім — тоді гравець просто тапає далі.
 * Якщо це останній діалог у сцені і choices порожній — серія/сцена завершується.
 */
data class Dialogue(
    val lines: List<DialogueLine>,
    val choices: List<Choice> = emptyList()
)

/**
 * Умова для автоматичного запуску сцени на основі стату або стосунків.
 * Якщо conditionStatId != null і гравець НЕ набрав conditionMinScore — сцена пропускається.
 */
data class SceneCondition(
    val statId: String,
    val minScore: Int
)

/**
 * Одна сцена = одна локація.
 * Може мати умову автоматичного запуску (condition).
 * Якщо condition != null і умова не виконана — сцена пропускається, гра переходить до наступної сцени в списку.
 * При автоматичній активації умовної сцени показується банер "Шлях {displayName стату}".
 * dialogues — список блоків діалогу, що виконуються послідовно.
 */
data class Scene(
    val id: String,
    val backgroundImageName: String,
    val dialogues: List<Dialogue>,
    val condition: SceneCondition? = null,
    val nextSceneId: String? = null
)

/** Серія (епізод). */
data class Episode(
    val id: String,
    val title: String,
    val scenes: List<Scene>
)

/** Сезон — контейнер для серій */
data class Season(
    val id: String,
    val episodes: List<Episode>
)

/**
 * Динамічний маршрут для фінальних сцен.
 * Наступна сцена визначається не фіксовано, а залежно від статів або стосунків гравця.
 *
 * Алгоритм (реалізований у PlayerSession):
 * 1. Збираємо стати що досягли passingScore → "кваліфіковані"
 * 2. Якщо жоден → defaultSceneId
 * 3. Якщо один → "{prefix}{statId}"
 * 4. Якщо кілька → беремо з найбільшим балом; нічия → balanceSceneId (якщо є) або lastChangedStat
 *
 * checkOnly — якщо задано, перевіряємо тільки стосунки з цим персонажем (ігноруємо стати).
 */
data class ConditionalRoute(
    val defaultSceneId: String,
    val balanceSceneId: String? = null,
    val prefix: String, // напр. "ending_" → "ending_wisdom"
    val checkOnly: String? = null
)

/**
 * Глобальні налаштування конкретної історії.
 *
 * stats — список усіх статів з прохідними балами
 * hasBalanceEnding — чи є таємний фінал балансу
 * characters — усі персонажі
 * items — усі предмети що можна отримати в цій історії (може бути порожнім)
 */
data class StorySettings(
    val stats: List<StoryStat>,
    val hasBalanceEnding: Boolean = false,
    val characters: List<Character>,
    val items: List<Item> = emptyList()
)

/** Повний вміст JSON-файлу конкретної історії */
data class StoryContent(
    val storySettings: StorySettings,
    val seasons: List<Season>
)

/**
 * Один запис у логу діалогу поточної серії.
 * Містить або репліку персонажа, або зроблений гравцем вибір.
 */
sealed class DialogLogEntry {
    data class Line(val characterName: String, val text: String) : DialogLogEntry()
    data class PlayerChoice(val text: String) : DialogLogEntry()
}