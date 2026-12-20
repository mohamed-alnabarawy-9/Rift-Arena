package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.R

object WeaponsCatalog {
    const val MAX_HP = 200
    const val MAX_KNIVES_PER_ROUND = 10
    const val MAX_GLOO_WALLS_PER_ROUND = 2
    const val GLOO_WALL_MAX_HP = 160
    const val GLOO_WALL_DURATION_MS = 28_000L
    const val KNIFE_DAMAGE = 45

    // 21 original realistic metallic + subtle emerald energy weapons across 7 categories.
    // Zero copyrighted names or game assets — purely inspired tactical archetypes.
    val weapons: List<WeaponSpec> = listOf(
        // 1. Assault Rifles (بنادق هجومية)
        WeaponSpec(
            id = "m4_vanguard",
            nameAr = "فانجارد M4",
            nameEn = "Vanguard M4",
            typeAr = "بندقية هجومية متوازنة",
            category = WeaponCategory.ASSAULT_RIFLE,
            meshStyle = WeaponMeshStyle.AR_M4,
            sfxProfile = WeaponSfxProfile.RIFLE,
            damage = 28,
            fireRateMs = 175L,
            rangeMeters = 36,
            magSize = 30,
            reserveAmmo = 120,
            reloadTimeMs = 1800L,
            accuracy = 82,
            recoilKick = 0.60f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF283138),
            descriptionAr = "هيكل معدني أسود متوازن بدقة عالية وثبات ممتاز للقتال متوسط المدى."
        ),
        WeaponSpec(
            id = "ak_obsidian",
            nameAr = "أوبسيديان AK",
            nameEn = "Obsidian AK",
            typeAr = "بندقية هجومية ثقيلة",
            category = WeaponCategory.ASSAULT_RIFLE,
            meshStyle = WeaponMeshStyle.AR_AK,
            sfxProfile = WeaponSfxProfile.HEAVY_RIFLE,
            damage = 37,
            fireRateMs = 215L,
            rangeMeters = 34,
            magSize = 28,
            reserveAmmo = 112,
            reloadTimeMs = 2100L,
            accuracy = 70,
            recoilKick = 0.92f,
            accentColor = Color(0xFF14B8A6),
            metalTint = Color(0xFF2D2A28),
            descriptionAr = "ضرر قوي جدًا لكل طلقة مع ارتداد ملموس ومقبض تكتيكي داكن."
        ),
        WeaponSpec(
            id = "scar_titan",
            nameAr = "تايتان SC",
            nameEn = "Titan SC",
            typeAr = "بندقية هجومية دقيقة",
            category = WeaponCategory.ASSAULT_RIFLE,
            meshStyle = WeaponMeshStyle.AR_SCAR,
            sfxProfile = WeaponSfxProfile.RIFLE,
            damage = 31,
            fireRateMs = 195L,
            rangeMeters = 38,
            magSize = 26,
            reserveAmmo = 104,
            reloadTimeMs = 1900L,
            accuracy = 86,
            recoilKick = 0.56f,
            accentColor = Color(0xFF22C55E),
            metalTint = Color(0xFF33393D),
            descriptionAr = "سكة علوية معدنية مع خط طاقة زمردي وثبات مميز في المسافات المتوسطة."
        ),

        // 2. SMG (رشاشات خفيفة)
        WeaponSpec(
            id = "mp40_razor",
            nameAr = "ريزر MP40",
            nameEn = "Razor MP40",
            typeAr = "رشاش خفيف سريع",
            category = WeaponCategory.SMG,
            meshStyle = WeaponMeshStyle.SMG_MP40,
            sfxProfile = WeaponSfxProfile.SMG,
            damage = 20,
            fireRateMs = 105L,
            rangeMeters = 20,
            magSize = 32,
            reserveAmmo = 160,
            reloadTimeMs = 1550L,
            accuracy = 68,
            recoilKick = 0.55f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF232B31),
            descriptionAr = "معدل إطلاق فائق للمواجهات القريبة ومخزن طويل معدني."
        ),
        WeaponSpec(
            id = "p90_vortex",
            nameAr = "فورتكس P90",
            nameEn = "Vortex P90",
            typeAr = "رشاش خفيف بمخزن كبير",
            category = WeaponCategory.SMG,
            meshStyle = WeaponMeshStyle.SMG_P90,
            sfxProfile = WeaponSfxProfile.SMG,
            damage = 19,
            fireRateMs = 95L,
            rangeMeters = 22,
            magSize = 48,
            reserveAmmo = 192,
            reloadTimeMs = 2050L,
            accuracy = 74,
            recoilKick = 0.48f,
            accentColor = Color(0xFF34D399),
            metalTint = Color(0xFF2A323A),
            descriptionAr = "تصميم علوي مدمج مع 48 طلقة متواصلة وخطوط تبريد زمردية."
        ),
        WeaponSpec(
            id = "mp5_pulse",
            nameAr = "بالس MP5",
            nameEn = "Pulse MP5",
            typeAr = "رشاش خفيف تكتيكي",
            category = WeaponCategory.SMG,
            meshStyle = WeaponMeshStyle.SMG_MP5,
            sfxProfile = WeaponSfxProfile.SMG,
            damage = 23,
            fireRateMs = 125L,
            rangeMeters = 25,
            magSize = 30,
            reserveAmmo = 150,
            reloadTimeMs = 1600L,
            accuracy = 80,
            recoilKick = 0.44f,
            accentColor = Color(0xFF059669),
            metalTint = Color(0xFF1F272E),
            descriptionAr = "تحكم سلس جدًا وتوازن رائع بين السرعة والدقة في الممرات."
        ),

        // 3. Shotguns (بنادق شوتجن)
        WeaponSpec(
            id = "m1887_twin",
            nameAr = "توين M1887",
            nameEn = "Twin M1887",
            typeAr = "شوتجن مزدوج الفوهة",
            category = WeaponCategory.SHOTGUN,
            meshStyle = WeaponMeshStyle.SHOTGUN_M1887,
            sfxProfile = WeaponSfxProfile.SHOTGUN,
            damage = 74,
            fireRateMs = 540L,
            rangeMeters = 13,
            magSize = 2,
            reserveAmmo = 24,
            reloadTimeMs = 1900L,
            accuracy = 62,
            recoilKick = 1.25f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF2E3236),
            descriptionAr = "انفجار معدني قريب المدى بطلقتين حاسمتين وتصميم قصير كلاسيكي."
        ),
        WeaponSpec(
            id = "m1014_breach",
            nameAr = "بريتش M1014",
            nameEn = "Breach M1014",
            typeAr = "شوتجن نصف آلي",
            category = WeaponCategory.SHOTGUN,
            meshStyle = WeaponMeshStyle.SHOTGUN_M1014,
            sfxProfile = WeaponSfxProfile.SHOTGUN,
            damage = 54,
            fireRateMs = 420L,
            rangeMeters = 15,
            magSize = 6,
            reserveAmmo = 36,
            reloadTimeMs = 2300L,
            accuracy = 66,
            recoilKick = 1.05f,
            accentColor = Color(0xFF14B8A6),
            metalTint = Color(0xFF262D33),
            descriptionAr = "6 طلقات شوتجن متتالية لاختراق الجبهات القريبة بسرعة."
        ),
        WeaponSpec(
            id = "spas_nova",
            nameAr = "نوفا SP12",
            nameEn = "Nova SP12",
            typeAr = "شوتجن تكتيكي ثقيل",
            category = WeaponCategory.SHOTGUN,
            meshStyle = WeaponMeshStyle.SHOTGUN_SPAS12,
            sfxProfile = WeaponSfxProfile.SHOTGUN,
            damage = 62,
            fireRateMs = 480L,
            rangeMeters = 14,
            magSize = 5,
            reserveAmmo = 30,
            reloadTimeMs = 2150L,
            accuracy = 64,
            recoilKick = 1.15f,
            accentColor = Color(0xFF22C55E),
            metalTint = Color(0xFF1D2429),
            descriptionAr = "درع حرارة معدني مثقب وقوة إيقاف عالية في المواجهات القريبة."
        ),

        // 4. Sniper Rifles (بنادق قنص)
        WeaponSpec(
            id = "awm_phantom",
            nameAr = "فانتوم AWM",
            nameEn = "Phantom AWM",
            typeAr = "قناصة بعيدة المدى",
            category = WeaponCategory.SNIPER,
            meshStyle = WeaponMeshStyle.SNIPER_AWM,
            sfxProfile = WeaponSfxProfile.SNIPER,
            damage = 96,
            fireRateMs = 1150L,
            rangeMeters = 52,
            magSize = 5,
            reserveAmmo = 25,
            reloadTimeMs = 2600L,
            accuracy = 96,
            recoilKick = 1.30f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF273430),
            descriptionAr = "منظار بصري دقيق وماسورة طويلة لهجمات القنص الحاسمة."
        ),
        WeaponSpec(
            id = "m82b_breaker",
            nameAr = "بريكر M82B",
            nameEn = "Breaker M82B",
            typeAr = "قناصة مضادة للدروع",
            category = WeaponCategory.SNIPER,
            meshStyle = WeaponMeshStyle.SNIPER_M82B,
            sfxProfile = WeaponSfxProfile.SNIPER,
            damage = 110,
            fireRateMs = 1350L,
            rangeMeters = 56,
            magSize = 4,
            reserveAmmo = 20,
            reloadTimeMs = 2900L,
            accuracy = 93,
            recoilKick = 1.48f,
            accentColor = Color(0xFF34D399),
            metalTint = Color(0xFF22282E),
            descriptionAr = "أعلى ضرر للقناصة مع قدرة ممتازة على إضعاف الجدران الواقية."
        ),
        WeaponSpec(
            id = "rail_eclipse",
            nameAr = "إكليبس E-Sniper",
            nameEn = "Eclipse E-Sniper",
            typeAr = "قناصة طاقة مستقبلية",
            category = WeaponCategory.SNIPER,
            meshStyle = WeaponMeshStyle.SNIPER_ENERGY,
            sfxProfile = WeaponSfxProfile.ENERGY_SNIPER,
            damage = 88,
            fireRateMs = 920L,
            rangeMeters = 55,
            magSize = 6,
            reserveAmmo = 30,
            reloadTimeMs = 2350L,
            accuracy = 98,
            recoilKick = 0.85f,
            accentColor = Color(0xFF00E59B),
            metalTint = Color(0xFF1B232B),
            descriptionAr = "ماسورة مغناطيسية مشقوقة بخطوط طاقة زمردية ودقة متناهية."
        ),

        // 5. Pistols (مسدسات)
        WeaponSpec(
            id = "deagle_apex",
            nameAr = "أبيكس DE",
            nameEn = "Apex DE",
            typeAr = "مسدس ثقيل عيار عالٍ",
            category = WeaponCategory.PISTOL,
            meshStyle = WeaponMeshStyle.PISTOL_DEAGLE,
            sfxProfile = WeaponSfxProfile.HEAVY_PISTOL,
            damage = 44,
            fireRateMs = 390L,
            rangeMeters = 24,
            magSize = 7,
            reserveAmmo = 35,
            reloadTimeMs = 1550L,
            accuracy = 78,
            recoilKick = 0.98f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF39424A),
            descriptionAr = "مسدس معدني مصقول بضرر مرتفع جدًا لكل طلقة."
        ),
        WeaponSpec(
            id = "g18_rapid",
            nameAr = "رابيد G18",
            nameEn = "Rapid G18",
            typeAr = "مسدس آلي سريع",
            category = WeaponCategory.PISTOL,
            meshStyle = WeaponMeshStyle.PISTOL_G18,
            sfxProfile = WeaponSfxProfile.PISTOL,
            damage = 18,
            fireRateMs = 135L,
            rangeMeters = 19,
            magSize = 18,
            reserveAmmo = 72,
            reloadTimeMs = 1350L,
            accuracy = 72,
            recoilKick = 0.50f,
            accentColor = Color(0xFF14B8A6),
            metalTint = Color(0xFF20262C),
            descriptionAr = "خفيف وسريع الإطلاق كسلاح ثانوي للطوارئ والمناورات السريعة."
        ),
        WeaponSpec(
            id = "epistol_ion",
            nameAr = "أيون E-Pistol",
            nameEn = "Ion E-Pistol",
            typeAr = "مسدس طاقة مستقبلي",
            category = WeaponCategory.PISTOL,
            meshStyle = WeaponMeshStyle.PISTOL_ENERGY,
            sfxProfile = WeaponSfxProfile.ENERGY_PISTOL,
            damage = 30,
            fireRateMs = 250L,
            rangeMeters = 26,
            magSize = 14,
            reserveAmmo = 56,
            reloadTimeMs = 1400L,
            accuracy = 88,
            recoilKick = 0.42f,
            accentColor = Color(0xFF00E59B),
            metalTint = Color(0xFF1A242D),
            descriptionAr = "تصميم انسيابي داكن بنواة طاقة زمردية ودقة متقدمة."
        ),

        // 6. Machine Guns (رشاشات ثقيلة)
        WeaponSpec(
            id = "m249_bastion",
            nameAr = "باستيون M249",
            nameEn = "Bastion M249",
            typeAr = "رشاش ثقيل للدعم",
            category = WeaponCategory.MACHINE_GUN,
            meshStyle = WeaponMeshStyle.LMG_M249,
            sfxProfile = WeaponSfxProfile.LMG,
            damage = 27,
            fireRateMs = 145L,
            rangeMeters = 33,
            magSize = 75,
            reserveAmmo = 150,
            reloadTimeMs = 3100L,
            accuracy = 72,
            recoilKick = 0.80f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF262D32),
            descriptionAr = "سعة مخزن ضخمة لتغطية المسارات ومواجهة الفرق الكبيرة."
        ),
        WeaponSpec(
            id = "m60_colossus",
            nameAr = "كولوسوس M60",
            nameEn = "Colossus M60",
            typeAr = "رشاش ثقيل عالي الضرر",
            category = WeaponCategory.MACHINE_GUN,
            meshStyle = WeaponMeshStyle.LMG_M60,
            sfxProfile = WeaponSfxProfile.LMG,
            damage = 34,
            fireRateMs = 185L,
            rangeMeters = 36,
            magSize = 60,
            reserveAmmo = 120,
            reloadTimeMs = 3000L,
            accuracy = 75,
            recoilKick = 0.90f,
            accentColor = Color(0xFF22C55E),
            metalTint = Color(0xFF2C3136),
            descriptionAr = "ماسورة ثقيلة ومخزن صندوقي يمنحان قوة نارية مستمرة."
        ),

        // 7. Extra Weapons (أسلحة إضافية وتكتيكية)
        WeaponSpec(
            id = "marksman_strike",
            nameAr = "سترايك DMR",
            nameEn = "Strike DMR",
            typeAr = "بندقية دقيقة نصف آلية",
            category = WeaponCategory.EXTRA,
            meshStyle = WeaponMeshStyle.EXTRA_MARKSMAN,
            sfxProfile = WeaponSfxProfile.HEAVY_RIFLE,
            damage = 48,
            fireRateMs = 340L,
            rangeMeters = 44,
            magSize = 15,
            reserveAmmo = 60,
            reloadTimeMs = 2050L,
            accuracy = 90,
            recoilKick = 0.72f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF273036),
            descriptionAr = "حل مثالي بين البنادق الهجومية والقناصة لمسافات متوسطة وبعيدة."
        ),
        WeaponSpec(
            id = "energy_bow",
            nameAr = "قوس الطاقة E-Bow",
            nameEn = "Arc E-Bow",
            typeAr = "قوس طاقة صامت",
            category = WeaponCategory.EXTRA,
            meshStyle = WeaponMeshStyle.EXTRA_ENERGY_BOW,
            sfxProfile = WeaponSfxProfile.BOW,
            damage = 68,
            fireRateMs = 680L,
            rangeMeters = 36,
            magSize = 1,
            reserveAmmo = 18,
            reloadTimeMs = 950L,
            accuracy = 94,
            recoilKick = 0.35f,
            accentColor = Color(0xFF00E59B),
            metalTint = Color(0xFF1B242B),
            descriptionAr = "إطار كربوني أسود بوتر طاقة زمردي وإطلاق صامت سريع."
        ),
        WeaponSpec(
            id = "energy_launcher",
            nameAr = "قاذف الطاقة E-X",
            nameEn = "Pulse Launcher",
            typeAr = "قاذف طاقة تكتيكي",
            category = WeaponCategory.EXTRA,
            meshStyle = WeaponMeshStyle.EXTRA_ENERGY_LAUNCHER,
            sfxProfile = WeaponSfxProfile.LAUNCHER,
            damage = 84,
            fireRateMs = 1200L,
            rangeMeters = 30,
            magSize = 3,
            reserveAmmo = 9,
            reloadTimeMs = 2700L,
            accuracy = 76,
            recoilKick = 1.40f,
            accentColor = Color(0xFF34D399),
            metalTint = Color(0xFF202A30),
            descriptionAr = "أسطوانة معدنية مدرّعة تطلق نبضات طاقة عالية التأثير."
        ),
        WeaponSpec(
            id = "combat_knife",
            nameAr = "سكين القتال المعدني",
            nameEn = "Apex Combat Knife",
            typeAr = "سلاح اشتباك تكتيكي",
            category = WeaponCategory.EXTRA,
            meshStyle = WeaponMeshStyle.EXTRA_COMBAT_KNIFE,
            sfxProfile = WeaponSfxProfile.KNIFE,
            damage = 46,
            fireRateMs = 360L,
            rangeMeters = 6,
            magSize = 10,
            reserveAmmo = 10,
            reloadTimeMs = 600L,
            accuracy = 100,
            recoilKick = 0.30f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF475569),
            descriptionAr = "نصل فولاذي مصقول بمقبض مضاد للانزلاق للمدى القريب.",
            isMelee = true
        )
    )

    // Backward-compatibility aliases for existing Firestore user profiles
    private val legacyAliases = mapOf(
        "pulse_pistol" to "epistol_ion",
        "burst_blaster" to "m4_vanguard",
        "rapid_blaster" to "mp5_pulse",
        "precision_blaster" to "awm_phantom",
        "scatter_blaster" to "m1014_breach"
    )

    val allWeapons: List<WeaponSpec>
        get() = weapons

    fun byId(id: String): WeaponSpec {
        val resolved = legacyAliases[id] ?: id
        return weapons.firstOrNull { it.id == resolved } ?: weapons.first()
    }

    fun byCategory(category: WeaponCategory): List<WeaponSpec> =
        weapons.filter { it.category == category }

    val avatars: List<AvatarPreset> = listOf(
        AvatarPreset("tactical_1", "صقر الساحة", Color(0xFFD4AF37), useGeneratedImage = true),
        AvatarPreset("hawk_gold", "القائد الذهبي", Color(0xFFD4AF37)),
        AvatarPreset("viper_green", "شبح الزمرد", Color(0xFF10B981)),
        AvatarPreset("shield_steel", "الدرع الفولاذي", Color(0xFF38BDF8)),
        AvatarPreset("shadow_red", "العنقاء", Color(0xFFEF4444))
    )

    val frames: List<FramePreset> = listOf(
        FramePreset("gold_hex", "إطار ذهبي", Color(0xFFD4AF37)),
        FramePreset("emerald_ops", "إطار زمردي", Color(0xFF10B981)),
        FramePreset("ice_shield", "إطار جليدي", Color(0xFF38BDF8)),
        FramePreset("steel_matte", "إطار فولاذي", Color(0xFF64748B)),
        FramePreset("crimson_elite", "إطار قرمزي", Color(0xFFEF4444))
    )

    val nameColors: List<Pair<String, String>> = listOf(
        "#D4AF37" to "ذهبي",
        "#FFFFFF" to "أبيض",
        "#10B981" to "زمردي",
        "#38BDF8" to "أزرق جليدي",
        "#F59E0B" to "كهرماني",
        "#F87171" to "أحمر"
    )
}
