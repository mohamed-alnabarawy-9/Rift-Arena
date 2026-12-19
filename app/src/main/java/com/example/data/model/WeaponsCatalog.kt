package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.R

data class WeaponSpec(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val descriptionAr: String,
    val specialTraitAr: String,
    val damage: Int,
    val fireRateMs: Long,
    val burstCount: Int,
    val magSize: Int,
    val reserveMax: Int,
    val reloadTimeMs: Long,
    val recoilKick: Float,
    val accuracy: Int, // 0..100
    val rangeLabelAr: String,
    val accentColor: Color,
    val drawableRes: Int? = null
)

data class AvatarPreset(
    val id: String,
    val labelAr: String,
    val accentColor: Color,
    val useGeneratedImage: Boolean = false
)

data class FramePreset(
    val id: String,
    val labelAr: String,
    val color: Color
)

object WeaponsCatalog {
    const val MAX_KNIVES_PER_ROUND = 10
    const val MAX_GLOO_WALLS_PER_ROUND = 2
    const val MAX_HP = 200
    const val KNIFE_DAMAGE = 45
    const val GLOO_WALL_MAX_HP = 250
    const val GLOO_WALL_DURATION_MS = 30_000L

    val allWeapons: List<WeaponSpec> = listOf(
        WeaponSpec(
            id = "pulse_pistol",
            nameEn = "Pulse Pistol",
            nameAr = "مسدس النبض",
            descriptionAr = "سلاح طاقة أساسي سريع بدقة ممتازة للمسافات القصيرة والمتوسطة.",
            specialTraitAr = "ارتداد خفيف • سرعة سحب عالية",
            damage = 26,
            fireRateMs = 260L,
            burstCount = 1,
            magSize = 15,
            reserveMax = 60,
            reloadTimeMs = 1100L,
            recoilKick = 0.25f,
            accuracy = 88,
            rangeLabelAr = "قصير - متوسط",
            accentColor = Color(0xFF2ECC71),
            drawableRes = R.drawable.img_weapon_pulse
        ),
        WeaponSpec(
            id = "burst_blaster",
            nameEn = "Burst Blaster",
            nameAr = "قاذف الدفعات",
            descriptionAr = "يطلق دفعات طاقة متتالية بقوة متوازنة وتحكم تكتيكي.",
            specialTraitAr = "دفعة 3 طلقات • قوة مضاعفة",
            damage = 22,
            fireRateMs = 460L,
            burstCount = 3,
            magSize = 18,
            reserveMax = 72,
            reloadTimeMs = 1500L,
            recoilKick = 0.45f,
            accuracy = 78,
            rangeLabelAr = "متوسط",
            accentColor = Color(0xFFD4AF37),
            drawableRes = R.drawable.img_weapon_blaster
        ),
        WeaponSpec(
            id = "rapid_blaster",
            nameEn = "Rapid Blaster",
            nameAr = "القاذف السريع",
            descriptionAr = "معدل إطلاق افتراضي مرتفع ومخزن كبير مع ارتداد متدرج.",
            specialTraitAr = "معدل إطلاق سريع • مخزن ضخم",
            damage = 16,
            fireRateMs = 120L,
            burstCount = 1,
            magSize = 32,
            reserveMax = 96,
            reloadTimeMs = 1750L,
            recoilKick = 0.58f,
            accuracy = 65,
            rangeLabelAr = "قصير - متوسط",
            accentColor = Color(0xFF4FC3F7)
        ),
        WeaponSpec(
            id = "precision_blaster",
            nameEn = "Precision Blaster",
            nameAr = "قاذف الدقة",
            descriptionAr = "نقطة تصويب مستقرة وطلقات متباعدة عالية الدقة داخل حدود الساحة.",
            specialTraitAr = "ضرر مركز • استقرار فائق",
            damage = 58,
            fireRateMs = 780L,
            burstCount = 1,
            magSize = 8,
            reserveMax = 32,
            reloadTimeMs = 2000L,
            recoilKick = 0.72f,
            accuracy = 97,
            rangeLabelAr = "بعيد (داخل الساحة)",
            accentColor = Color(0xFFF0CF65)
        ),
        WeaponSpec(
            id = "scatter_blaster",
            nameEn = "Scatter Blaster",
            nameAr = "القاذف المشتت",
            descriptionAr = "سلاح قصير المدى بتأثير انتشار طاقة مميز وحاسم في المسافات القريبة.",
            specialTraitAr = "انتشار قريب • أثر صدمة مرئي",
            damage = 64,
            fireRateMs = 860L,
            burstCount = 1,
            magSize = 6,
            reserveMax = 24,
            reloadTimeMs = 2300L,
            recoilKick = 0.90f,
            accuracy = 52,
            rangeLabelAr = "قريب جدًا",
            accentColor = Color(0xFFD93838)
        )
    )

    fun byId(id: String): WeaponSpec =
        allWeapons.firstOrNull { it.id == id } ?: allWeapons.first()

    val avatars: List<AvatarPreset> = listOf(
        AvatarPreset("tactical_1", "القناع التكتيكي", Color(0xFFD4AF37), useGeneratedImage = true),
        AvatarPreset("hawk_gold", "الصقر الذهبي", Color(0xFFF0CF65)),
        AvatarPreset("viper_green", "الأفعى الخضراء", Color(0xFF2ECC71)),
        AvatarPreset("shield_steel", "الدرع المعدني", Color(0xFF4FC3F7)),
        AvatarPreset("phantom_red", "الشبح الأحمر", Color(0xFFD93838))
    )

    val frames: List<FramePreset> = listOf(
        FramePreset("gold_hex", "إطار ذهبي", Color(0xFFD4AF37)),
        FramePreset("emerald_ops", "إطار أخضر عمليات", Color(0xFF2ECC71)),
        FramePreset("ice_frost", "إطار جليدي", Color(0xFF4FC3F7)),
        FramePreset("crimson_elite", "إطار أحمر نخبة", Color(0xFFD93838)),
        FramePreset("steel_matte", "إطار رمادي معدني", Color(0xFF7D8B99))
    )

    val nameColors: List<Pair<String, String>> = listOf(
        "#F4F6F8" to "أبيض",
        "#D4AF37" to "ذهبي",
        "#2ECC71" to "أخضر",
        "#4FC3F7" to "جليدي",
        "#FF6B6B" to "أحمر"
    )
}
