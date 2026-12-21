package com.example.data.model

import androidx.compose.ui.graphics.Color

object WeaponsCatalog {
    const val MAX_HP = 1000
    const val MAX_TRUSTED_SHOT_DAMAGE = 300
    const val MATCH_PRIMARY_ID = "m4_vanguard"
    const val MATCH_SECONDARY_ID = "g18_tactical"

    /**
     * 13 original metallic PBR-styled weapons across the final 4 requested categories:
     * 1. Pistols (مسدسات) — Semi-auto
     * 2. Automatic Machine Guns / SMGs (رشاشات آلية) — Full-auto hold-to-fire
     * 3. Assault Rifles (بنادق هجومية) — Full-auto hold-to-fire
     * 4. Long-Range Sniper Rifles (قناصات بعيدة المدى) — Bolt-action single shot + optical scope
     */
    val weapons: List<WeaponSpec> = listOf(
        // 1. Pistols (مسدسات)
        WeaponSpec(
            id = "deagle_apex",
            nameAr = "أبيكس DE",
            nameEn = "Apex DE",
            typeAr = "مسدس ثقيل نصف آلي",
            category = WeaponCategory.PISTOL,
            fireMode = FireMode.SEMI_AUTO,
            meshStyle = WeaponMeshStyle.PISTOL_DEAGLE,
            sfxProfile = WeaponSfxProfile.HEAVY_PISTOL,
            damage = 42,
            headshotMultiplier = 1.9f,
            fireRateMs = 340L,
            rangeMeters = 26,
            magSize = 7,
            reserveAmmo = 35,
            reloadTimeMs = 1500L,
            accuracy = 82,
            recoilKick = 0.95f,
            scopeZoom = 1.35f,
            accentColor = Color(0xFFD4AF37),
            metalTint = Color(0xFF39424A),
            descriptionAr = "مسدس معدني ثقيل بنشان أخضر مضيء وضرر مرتفع لكل ضغطة."
        ),
        WeaponSpec(
            id = "g18_tactical",
            nameAr = "مسدس عادي",
            nameEn = "Standard Pistol",
            typeAr = "مسدس شبه آلي • طلقة واحدة",
            category = WeaponCategory.PISTOL,
            fireMode = FireMode.SEMI_AUTO,
            meshStyle = WeaponMeshStyle.PISTOL_G18,
            sfxProfile = WeaponSfxProfile.PISTOL,
            damage = 68,
            headshotMultiplier = 2.0f,
            fireRateMs = 250L,
            rangeMeters = 26,
            magSize = 12,
            reserveAmmo = 48,
            reloadTimeMs = 1350L,
            accuracy = 90,
            recoilKick = 0.62f,
            scopeZoom = 1.35f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF22282F),
            descriptionAr = "مسدس مدمج شبه آلي: طلقة واحدة دقيقة لكل ضغطة مع مضاعف رأس عالٍ."
        ),
        WeaponSpec(
            id = "epistol_ion",
            nameAr = "أيون E-Pistol",
            nameEn = "Ion E-Pistol",
            typeAr = "مسدس نبضي تكتيكي",
            category = WeaponCategory.PISTOL,
            fireMode = FireMode.SEMI_AUTO,
            meshStyle = WeaponMeshStyle.PISTOL_ENERGY,
            sfxProfile = WeaponSfxProfile.ENERGY_PISTOL,
            damage = 34,
            headshotMultiplier = 1.9f,
            fireRateMs = 240L,
            rangeMeters = 28,
            magSize = 14,
            reserveAmmo = 56,
            reloadTimeMs = 1400L,
            accuracy = 89,
            recoilKick = 0.44f,
            scopeZoom = 1.40f,
            accentColor = Color(0xFF00E59B),
            metalTint = Color(0xFF1A242D),
            descriptionAr = "مسدس مستقبلي أسود بنواة خضراء داكنة ودقة متقدمة."
        ),

        // 2. Automatic Machine Guns / SMGs (رشاشات آلية)
        WeaponSpec(
            id = "mp40_razor",
            nameAr = "ريزر MP40",
            nameEn = "Razor MP40",
            typeAr = "رشاش آلي سريع",
            category = WeaponCategory.AUTOMATIC_SMG,
            fireMode = FireMode.FULL_AUTO,
            meshStyle = WeaponMeshStyle.SMG_MP40,
            sfxProfile = WeaponSfxProfile.SMG,
            damage = 20,
            headshotMultiplier = 1.65f,
            fireRateMs = 95L,
            rangeMeters = 22,
            magSize = 32,
            reserveAmmo = 160,
            reloadTimeMs = 1550L,
            accuracy = 70,
            recoilKick = 0.52f,
            scopeZoom = 1.45f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF232B31),
            descriptionAr = "استمر بالضغط للرش السريع في المواجهات القريبة والمتوسطة."
        ),
        WeaponSpec(
            id = "p90_vortex",
            nameAr = "فورتكس P90",
            nameEn = "Vortex P90",
            typeAr = "رشاش آلي بمخزن 48",
            category = WeaponCategory.AUTOMATIC_SMG,
            fireMode = FireMode.FULL_AUTO,
            meshStyle = WeaponMeshStyle.SMG_P90,
            sfxProfile = WeaponSfxProfile.SMG,
            damage = 19,
            headshotMultiplier = 1.65f,
            fireRateMs = 88L,
            rangeMeters = 24,
            magSize = 48,
            reserveAmmo = 192,
            reloadTimeMs = 2000L,
            accuracy = 75,
            recoilKick = 0.45f,
            scopeZoom = 1.50f,
            accentColor = Color(0xFF34D399),
            metalTint = Color(0xFF2A323A),
            descriptionAr = "مخزن علوي مدمج يسمح برش مستمر كثيف بثبات ممتاز."
        ),
        WeaponSpec(
            id = "mp5_pulse",
            nameAr = "بالس MP5",
            nameEn = "Pulse MP5",
            typeAr = "رشاش آلي تكتيكي",
            category = WeaponCategory.AUTOMATIC_SMG,
            fireMode = FireMode.FULL_AUTO,
            meshStyle = WeaponMeshStyle.SMG_MP5,
            sfxProfile = WeaponSfxProfile.SMG,
            damage = 23,
            headshotMultiplier = 1.75f,
            fireRateMs = 115L,
            rangeMeters = 26,
            magSize = 30,
            reserveAmmo = 150,
            reloadTimeMs = 1600L,
            accuracy = 81,
            recoilKick = 0.42f,
            scopeZoom = 1.55f,
            accentColor = Color(0xFFD4AF37),
            metalTint = Color(0xFF1F272E),
            descriptionAr = "تحكم سلس في الارتداد مع سرعة إطلاق متوازنة."
        ),
        WeaponSpec(
            id = "m249_bastion",
            nameAr = "باستيون M249",
            nameEn = "Bastion M249",
            typeAr = "رشاش آلي ثقيل",
            category = WeaponCategory.AUTOMATIC_SMG,
            fireMode = FireMode.FULL_AUTO,
            meshStyle = WeaponMeshStyle.LMG_M249,
            sfxProfile = WeaponSfxProfile.LMG,
            damage = 26,
            headshotMultiplier = 1.7f,
            fireRateMs = 130L,
            rangeMeters = 34,
            magSize = 75,
            reserveAmmo = 150,
            reloadTimeMs = 2900L,
            accuracy = 73,
            recoilKick = 0.78f,
            scopeZoom = 1.55f,
            accentColor = Color(0xFF10B981),
            metalTint = Color(0xFF262D32),
            descriptionAr = "قوة نارية متواصلة بسعة مخزن ضخمة للسيطرة على الساحة."
        ),

        // 3. Assault Rifles (بنادق هجومية)
        WeaponSpec(
            id = "m4_vanguard",
            nameAr = "رشاش آلي",
            nameEn = "Automatic Rifle",
            typeAr = "رشاش آلي مستمر",
            category = WeaponCategory.ASSAULT_RIFLE,
            fireMode = FireMode.FULL_AUTO,
            meshStyle = WeaponMeshStyle.AR_M4,
            sfxProfile = WeaponSfxProfile.RIFLE,
            damage = 46,
            headshotMultiplier = 1.85f,
            fireRateMs = 130L,
            rangeMeters = 38,
            magSize = 30,
            reserveAmmo = 120,
            reloadTimeMs = 1800L,
            accuracy = 84,
            recoilKick = 0.58f,
            scopeZoom = 1.75f,
            accentColor = Color(0xFFD4AF37),
            metalTint = Color(0xFF252D34),
            descriptionAr = "رشاش آلي بهيكل معدني أسود: إطلاق متواصل عند الضغط المطوّل وتوقف فوري عند الرفع."
        ),
        WeaponSpec(
            id = "ak_obsidian",
            nameAr = "أوبسيديان AK",
            nameEn = "Obsidian AK",
            typeAr = "بندقية هجومية ثقيلة",
            category = WeaponCategory.ASSAULT_RIFLE,
            fireMode = FireMode.FULL_AUTO,
            meshStyle = WeaponMeshStyle.AR_AK,
            sfxProfile = WeaponSfxProfile.HEAVY_RIFLE,
            damage = 37,
            headshotMultiplier = 1.9f,
            fireRateMs = 185L,
            rangeMeters = 36,
            magSize = 28,
            reserveAmmo = 112,
            reloadTimeMs = 2050L,
            accuracy = 72,
            recoilKick = 0.90f,
            scopeZoom = 1.75f,
            accentColor = Color(0xFF14B8A6),
            metalTint = Color(0xFF2D2A28),
            descriptionAr = "ضرر قوي جدًا لكل طلقة مع ارتداد متدرج واقعي."
        ),
        WeaponSpec(
            id = "scar_titan",
            nameAr = "تايتان SC",
            nameEn = "Titan SC",
            typeAr = "بندقية هجومية دقيقة",
            category = WeaponCategory.ASSAULT_RIFLE,
            fireMode = FireMode.FULL_AUTO,
            meshStyle = WeaponMeshStyle.AR_SCAR,
            sfxProfile = WeaponSfxProfile.RIFLE,
            damage = 32,
            headshotMultiplier = 1.85f,
            fireRateMs = 165L,
            rangeMeters = 40,
            magSize = 26,
            reserveAmmo = 104,
            reloadTimeMs = 1850L,
            accuracy = 88,
            recoilKick = 0.54f,
            scopeZoom = 1.9f,
            accentColor = Color(0xFF22C55E),
            metalTint = Color(0xFF33393D),
            descriptionAr = "سكة علوية معدنية مع خط طاقة أخضر ودقة عالية للمسافات المتوسطة."
        ),

        // 4. Long-Range Sniper Rifles (قناصات بعيدة المدى)
        WeaponSpec(
            id = "awm_phantom",
            nameAr = "فانتوم AWM",
            nameEn = "Phantom AWM",
            typeAr = "قناصة بعيدة المدى (منظار x4)",
            category = WeaponCategory.SNIPER,
            fireMode = FireMode.BOLT_ACTION,
            meshStyle = WeaponMeshStyle.SNIPER_AWM,
            sfxProfile = WeaponSfxProfile.SNIPER,
            damage = 96,
            headshotMultiplier = 2.15f,
            fireRateMs = 1200L,
            boltCycleMs = 1150L,
            rangeMeters = 60,
            magSize = 5,
            reserveAmmo = 25,
            reloadTimeMs = 2550L,
            accuracy = 97,
            recoilKick = 1.28f,
            scopeZoom = 4.0f,
            accentColor = Color(0xFFD4AF37),
            metalTint = Color(0xFF273430),
            descriptionAr = "طلقة واحدة لكل ضغطة مع تلقيم ترباس بين الطلقات ومنظار بصري x4."
        ),
        WeaponSpec(
            id = "m82b_breaker",
            nameAr = "بريكر M82B",
            nameEn = "Breaker M82B",
            typeAr = "قناصة ثقيلة (منظار x8)",
            category = WeaponCategory.SNIPER,
            fireMode = FireMode.BOLT_ACTION,
            meshStyle = WeaponMeshStyle.SNIPER_M82B,
            sfxProfile = WeaponSfxProfile.SNIPER,
            damage = 112,
            headshotMultiplier = 2.2f,
            fireRateMs = 1400L,
            boltCycleMs = 1350L,
            rangeMeters = 68,
            magSize = 4,
            reserveAmmo = 20,
            reloadTimeMs = 2850L,
            accuracy = 94,
            recoilKick = 1.46f,
            scopeZoom = 8.0f,
            accentColor = Color(0xFF34D399),
            metalTint = Color(0xFF22282E),
            descriptionAr = "أعلى ضرر قنص بعيد المدى مع منظار x8 وتفريق واضح بين الرأس والجسم."
        ),
        WeaponSpec(
            id = "rail_eclipse",
            nameAr = "إكليبس E-Sniper",
            nameEn = "Eclipse E-Sniper",
            typeAr = "قناصة نبضية (منظار x6)",
            category = WeaponCategory.SNIPER,
            fireMode = FireMode.BOLT_ACTION,
            meshStyle = WeaponMeshStyle.SNIPER_ENERGY,
            sfxProfile = WeaponSfxProfile.ENERGY_SNIPER,
            damage = 88,
            headshotMultiplier = 2.2f,
            fireRateMs = 1000L,
            boltCycleMs = 950L,
            rangeMeters = 64,
            magSize = 6,
            reserveAmmo = 30,
            reloadTimeMs = 2350L,
            accuracy = 98,
            recoilKick = 0.88f,
            scopeZoom = 6.0f,
            accentColor = Color(0xFF00E59B),
            metalTint = Color(0xFF1B232B),
            descriptionAr = "ماسورة مغناطيسية مشقوقة بخطوط خضراء داكنة ومنظار بصري x6."
        )
    )

    // Backward-compatibility aliases for existing Firestore profiles (zero knives/removed items)
    private val legacyAliases = mapOf(
        "pulse_pistol" to "epistol_ion",
        "g18_rapid" to "g18_tactical",
        "burst_blaster" to "m4_vanguard",
        "rapid_blaster" to "mp5_pulse",
        "precision_blaster" to "awm_phantom",
        "scatter_blaster" to "m4_vanguard",
        "m1887_twin" to "m4_vanguard",
        "m1014_breach" to "m4_vanguard",
        "spas_nova" to "ak_obsidian",
        "m60_colossus" to "m249_bastion",
        "marksman_strike" to "scar_titan",
        "energy_bow" to "rail_eclipse",
        "energy_launcher" to "m82b_breaker",
        "combat_knife" to "deagle_apex"
    )

    val allWeapons: List<WeaponSpec>
        get() = weapons

    /** Strictly the 2 approved active match weapons: Automatic Rifle (Slot 1) and Standard Pistol (Slot 2). */
    val matchWeapons: List<WeaponSpec>
        get() = listOf(byId(MATCH_PRIMARY_ID), byId(MATCH_SECONDARY_ID))

    fun matchWeaponBySlot(slot: Long): WeaponSpec =
        if (slot == 2L) byId(MATCH_SECONDARY_ID) else byId(MATCH_PRIMARY_ID)

    fun byId(id: String): WeaponSpec {
        val resolved = legacyAliases[id] ?: id
        return weapons.firstOrNull { it.id == resolved } ?: weapons.first { it.id == MATCH_PRIMARY_ID }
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
