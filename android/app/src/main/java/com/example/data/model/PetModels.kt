package com.example.data.model

data class PetStage(
    val index: Int,
    val name: String,
    val minXp: Int,
    val hint: String
)

data class PetProgress(
    val stage: PetStage,
    val level: Int,
    val currentLevelMinXp: Int,
    val nextLevelMinXp: Int,
    val xpIntoLevel: Int,
    val xpForNextLevel: Int,
    val progressFraction: Float,
    val masteryRank: Int
)

data class PetAccessory(
    val id: String,
    val name: String,
    val emoji: String,
    val minXp: Int
)

data class PetSpecies(val id: String, val name: String, val emoji: String, val color: Long)

data class PetState(
    val name: String,
    val xp: Int = 0,
    val accessories: List<String> = emptyList(),
    val equipped: List<String> = emptyList(),
    val pageLedger: Map<String, Int> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val speciesId: String = "lavender",
    val collection: Map<String, String> = emptyMap(),
    val archivedXp: Map<String, Int> = emptyMap(),
    val completionOwners: Map<String, String> = emptyMap(),
    val xpOverflow: Map<String, Long> = emptyMap()
)

object PetCatalog {
    const val MAX_XP = 30_000
    val species = listOf(
        PetSpecies("lavender", "Лавандовый дракон", "🐉", 0xFFB49AD9L),
        PetSpecies("rose", "Розовый дракон", "🐉", 0xFFE8A6C5L),
        PetSpecies("phoenix", "Огненный феникс", "🐦‍🔥", 0xFFE98A63L),
        PetSpecies("unicorn", "Лунный единорог", "🦄", 0xFFE8C4E5L),
        PetSpecies("griffin", "Изумрудный грифон", "🦅", 0xFF76B89AL),
        PetSpecies("ice", "Ледяной дракон", "🐉", 0xFF8ECDE5L),
        PetSpecies("chimera", "Золотая химера", "🦁", 0xFFE3BB65L),
        PetSpecies("kitsune", "Сумеречная кицунэ", "🦊", 0xFFA18AC9L),
        PetSpecies("leviathan", "Морской левиафан", "🐲", 0xFF65B9C3L),
        PetSpecies("wyvern", "Рубиновая виверна", "🐉", 0xFFC66B85L),
        PetSpecies("pegasus", "Звёздный пегас", "🐴", 0xFF788DC8L)
    )
    fun speciesFor(id: String) = species.firstOrNull { it.id == id } ?: species.first()
    fun availableEggs(pet: PetState) = species.filter { it.id != pet.speciesId && it.id !in pet.collection }
    fun hatchNext(pet: PetState, id: String): PetState? {
        if (pet.xp < MAX_XP || availableEggs(pet).none { it.id == id }) return null
        return pet.copy(name = speciesFor(id).name, xp = 0, speciesId = id, collection = pet.collection + (pet.speciesId to pet.name), archivedXp = pet.archivedXp + (pet.speciesId to pet.xp), accessories = pet.accessories.filter { it in giftIds }, equipped = emptyList(), createdAt = System.currentTimeMillis())
    }

    val defaultNames = listOf("Луми", "Фиал", "Лаврик", "Ирис", "Пикси", "Аметист", "Сирень")

    val stages = listOf(
        PetStage(
            index = 0,
            name = "Мифическое яйцо",
            minXp = 0,
            hint = "Внутри яйца спит маленький питомец. Читай книги, чтобы помочь ему вылупиться!"
        ),
        PetStage(
            index = 1,
            name = "Любознательный малыш",
            minXp = 50,
            hint = "С интересом заглядывает в первые главы и запоминает героев."
        ),
        PetStage(
            index = 2,
            name = "Искатель историй",
            minXp = 150,
            hint = "Растёт с каждой страницей и любит новые сюжеты."
        ),
        PetStage(
            index = 3,
            name = "Юный хранитель",
            minXp = 350,
            hint = "Он уже умеет беречь самые удивительные истории."
        ),
        PetStage(
            index = 4,
            name = "Книжный ученик",
            minXp = 700,
            hint = "Смело осваивает целые романы и собирает мудрость строк."
        ),
        PetStage(
            index = 5,
            name = "Хранитель страниц",
            minXp = 1_200,
            hint = "Уверенно ориентируется в десятках историй и миров."
        ),
        PetStage(
            index = 6,
            name = "Собиратель глав",
            minXp = 2_000,
            hint = "Его сокровищница полна любимых цитат и ярких финалов."
        ),
        PetStage(
            index = 7,
            name = "Мастер переплёта",
            minXp = 3_500,
            hint = "Настоящий знаток книг, для которого чтение — часть жизни."
        ),
        PetStage(
            index = 8,
            name = "Архивариус снов",
            minXp = 5_000,
            hint = "Хранит воспоминания о сотнях прочитанных приключений."
        ),
        PetStage(
            index = 9,
            name = "Мудрец библиотеки",
            minXp = 7_500,
            hint = "Спокойный и мудрый спутник самых увлечённых читателей."
        ),
        PetStage(
            index = 10,
            name = "Властелин томов",
            minXp = 11_000,
            hint = "Его крылья окрепли от тысяч прочитанных страниц."
        ),
        PetStage(
            index = 11,
            name = "Легендарный летописец",
            minXp = 16_000,
            hint = "Спутник, прошедший сквозь целые эпохи книжных вселенных."
        ),
        PetStage(
            index = 12,
            name = "Звёздный спутник",
            minXp = 22_000,
            hint = "Сияет лавандовым светом, освещая путь к новым вершинам чтения."
        ),
        PetStage(
            index = 13,
            name = "Бессмертный хранитель книг",
            minXp = 30_000,
            hint = "Высшая форма книжного спутника. Теперь можно выбрать новое яйцо."
        )
    )

    val giftIds = setOf("friendship_star", "constellation_ribbon", "unity_pendant")
    val accessories = listOf(
        PetAccessory("friendship_star", "Звезда дружбы", "⭐", 0),
        PetAccessory("constellation_ribbon", "Лента созвездий", "🎀", 0),
        PetAccessory("unity_pendant", "Кулон единства", "💎", 0),
        PetAccessory(id = "scarf", name = "Лавандовый шарфик", emoji = "🧣", minXp = 25),
        PetAccessory(id = "glasses", name = "Очки читателя", emoji = "👓", minXp = 100),
        PetAccessory(id = "crown", name = "Корона знаний", emoji = "👑", minXp = 250),
        PetAccessory(id = "wings", name = "Крылья мечты", emoji = "🪽", minXp = 500),
        PetAccessory(id = "book", name = "Любимый том", emoji = "📖", minXp = 1_200),
        PetAccessory(id = "garland", name = "Цветочный венок", emoji = "🌸", minXp = 3_000),
        PetAccessory(id = "stars", name = "Звёздная аура", emoji = "✨", minXp = 7_000),
        PetAccessory(id = "cape", name = "Королевская мантия", emoji = "🧥", minXp = 15_000),
        PetAccessory("crystal", "Кристалл мудрости", "💎", 17_500),
        PetAccessory("moon", "Лунный амулет", "🌙", 20_000),
        PetAccessory("halo", "Золотой нимб", "☀️", 23_000),
        PetAccessory("constellation", "Созвездие хранителя", "🌌", 26_000),
        PetAccessory("legend", "Печать легенды", "🏅", 30_000)
    )

    fun stageForXp(xp: Int): PetStage =
        stages.lastOrNull { xp >= it.minXp } ?: stages.first()

    fun nextStageForXp(xp: Int): PetStage? =
        stages.firstOrNull { it.minXp > xp }

    fun progressForXp(xp: Int): PetProgress {
        val safeXp = xp.coerceIn(0, MAX_XP)
        val stage = stageForXp(safeXp)
        val nextStage = nextStageForXp(safeXp)
        if (nextStage != null) {
            val span = (nextStage.minXp - stage.minXp).coerceAtLeast(1)
            val into = (safeXp - stage.minXp).coerceAtLeast(0)
            return PetProgress(
                stage = stage,
                level = stage.index + 1,
                currentLevelMinXp = stage.minXp,
                nextLevelMinXp = nextStage.minXp,
                xpIntoLevel = into,
                xpForNextLevel = (nextStage.minXp - safeXp).coerceAtLeast(0),
                progressFraction = (into.toFloat() / span.toFloat()).coerceIn(0f, 1f),
                masteryRank = 0
            )
        }

        val lastStage = stages.last()
        return PetProgress(lastStage, 14, MAX_XP, MAX_XP, 0, 0, 1f, 0)
    }
}
