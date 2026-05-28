package com.example.novel.data

/**
 * Опис базової інформації про історію для відображення у головному меню
 */
data class Story(
    val id: String,
    val title: String,
    val description: String,
    val coverImageName: String
)

/**
 * Кореневий контейнер для списку історій, що завантажується з головного файлу конфігурації
 */
data class StoriesList(val stories: List<Story>)

data class Season(
    val id: String,
    val title: String,
    val episodes: List<Episode>
)

data class Episode(
    val id: String,
    val title: String,
    val scenes: List<Scene>
)

data class Scene(
    val id: String,
    val backgroundImageName: String,
    val dialogue: List<DialogueLine>,
    val choices: List<Choice>
)

/** Типи персонажів у грі */
enum class CharacterType { MC, COMPANION, NPC }

/** Опис персонажа для конкретної історії */
data class StoryCharacter(
    val id: String,
    val name: String,
    val type: CharacterType,
    val imageName: String
)

/**
 * Представляє один рядок тексту в діалозі гри
 */
data class DialogueLine(
    val characterId: String?,
    val characterName: String?,
    val text: String
)

/**
 * Налаштування динамічного маршруту — використовується, коли наступна сцена
 * визначається не фіксовано, а залежно від накопичених статів або стосунків.
 *
 * @param defaultSceneId  сцена за замовчуванням, якщо жодна умова не виконана
 * @param balanceSceneId  спеціальна сцена для ситуації ідеального балансу між статами
 * @param prefix          префікс, що додається до назви стату для формування ID сцени
 *                        (наприклад, prefix="ending_" + "wisdom" → "ending_wisdom")
 * @param checkOnly       якщо задано — перевіряється тільки стосунок з цим персонажем,
 *                        загальні стати ігноруються
 */
data class ConditionalRoute(
    val defaultSceneId: String,
    val balanceSceneId: String?,
    val prefix: String,
    val checkOnly: String? = null
)

/**
 * Варіант вибору гравця всередині сцени.
 *
 * Механіки:
 * - statChanges / relationshipChanges — зміни після вибору (можуть бути від'ємними)
 * - conditionalRoutes — якщо задано, наступна сцена обчислюється динамічно
 * - requiredStatName / requiredStatValue — кнопка недоступна якщо умова не виконана
 * - requiredItem — кнопка недоступна якщо предмет відсутній в інвентарі
 * - awardItem — додає предмет до інвентарю після вибору
 */
data class Choice(
    val text: String,
    val nextSceneId: String,
    val statChanges: Map<String, Int>? = null,
    val relationshipChanges: Map<String, Int>? = null,
    val conditionalRoutes: ConditionalRoute? = null,

    val requiredStatName: String? = null,
    val requiredStatValue: Int? = null,
    val awardItem: String? = null,
    val requiredItem: String? = null
)

/**
 * Глобальні пороги для динамічних маршрутів та фіналів.
 *  * passingScores — мінімальний бал для кожного стату/компаньйона,
 *  * щоб відповідна гілка вважалась досягнутою.
 */
data class StorySettings(
    val passingScores: Map<String, Int>,
    val hasBalanceEnding: Boolean,
    val characters: List<StoryCharacter>
)

/**
 * Повний вміст JSON-файлу конкретної історії
 */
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