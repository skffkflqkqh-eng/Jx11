package com.example.jx11mapper

import android.content.Context
import androidx.core.content.edit

enum class ButtonAction(val label: String) {
    PASS_THROUGH("기본 동작 유지"),
    SCROLL_DOWN("아래로 스크롤"),
    SCROLL_UP("위로 스크롤"),
    PAGE_NEXT("다음 페이지(우→좌)"),
    PAGE_PREV("이전 페이지(좌→우)"),
    VOL_UP("볼륨 올리기"),
    VOL_DOWN("볼륨 내리기"),
    MEDIA_PLAY_PAUSE("재생 / 일시정지"),
    BACK("뒤로 가기"),
    HOME("홈 화면")
}

enum class PressType(val key: String, val label: String) {
    SINGLE("single", "한 번 누르기"),
    DOUBLE("double", "두 번 누르기"),
    LONG("long", "길게 누르기")
}

data class ScrollProfile(
    val distanceRatio: Float,
    val durationMs: Long,
    val invertWheel: Boolean
)

object Jx11Prefs {
    private const val FILE = "jx11_mapper_prefs"
    private const val KEY_PROFILES = "saved_profiles"
    private const val KEY_LAST_CODE = "last_key_code"
    private const val KEY_LAST_PKG = "last_foreground_pkg"
    const val DEFAULT_PROFILE = "default"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun getProfiles(ctx: Context): List<String> {
        val saved = prefs(ctx).getStringSet(KEY_PROFILES, emptySet()).orEmpty()
        return listOf(DEFAULT_PROFILE) + saved.filter { it != DEFAULT_PROFILE }.sorted()
    }

    fun addProfile(ctx: Context, packageName: String) {
        val clean = packageName.trim()
        if (clean.isEmpty() || clean == DEFAULT_PROFILE) return
        val next = getProfiles(ctx).toMutableSet().apply { add(clean) }
        prefs(ctx).edit { putStringSet(KEY_PROFILES, next) }
    }

    fun removeProfile(ctx: Context, packageName: String) {
        if (packageName == DEFAULT_PROFILE) return
        val next = getProfiles(ctx).toMutableSet().apply { remove(packageName) }
        prefs(ctx).edit { putStringSet(KEY_PROFILES, next) }
    }

    fun resolveProfile(ctx: Context, foregroundPkg: String?): String {
        if (!foregroundPkg.isNullOrBlank() && getProfiles(ctx).contains(foregroundPkg)) {
            return foregroundPkg
        }
        return DEFAULT_PROFILE
    }

    fun getScrollProfile(ctx: Context, profile: String): ScrollProfile {
        val p = prefs(ctx)
        val fallbackDist = p.getFloat("dist_$DEFAULT_PROFILE", 0.45f)
        val fallbackDur = p.getLong("dur_$DEFAULT_PROFILE", 220L)
        val fallbackInv = p.getBoolean("inv_$DEFAULT_PROFILE", false)
        return ScrollProfile(
            distanceRatio = p.getFloat("dist_$profile", fallbackDist),
            durationMs = p.getLong("dur_$profile", fallbackDur),
            invertWheel = p.getBoolean("inv_$profile", fallbackInv)
        )
    }

    fun saveScrollProfile(ctx: Context, profile: String, distanceRatio: Float, durationMs: Long, invert: Boolean) {
        addProfile(ctx, profile)
        prefs(ctx).edit {
            putFloat("dist_$profile", distanceRatio.coerceIn(0.10f, 0.85f))
            putLong("dur_$profile", durationMs.coerceIn(60L, 800L))
            putBoolean("inv_$profile", invert)
        }
    }

    fun getMapping(ctx: Context, profile: String, keyCode: Int, press: PressType): ButtonAction {
        val p = prefs(ctx)
        val raw = p.getString("map_${profile}_${keyCode}_${press.key}", null)
            ?: p.getString("map_${DEFAULT_PROFILE}_${keyCode}_${press.key}", null)
            ?: return ButtonAction.PASS_THROUGH
        return runCatching { ButtonAction.valueOf(raw) }.getOrDefault(ButtonAction.PASS_THROUGH)
    }

    fun setMapping(ctx: Context, profile: String, keyCode: Int, press: PressType, action: ButtonAction) {
        addProfile(ctx, profile)
        prefs(ctx).edit { putString("map_${profile}_${keyCode}_${press.key}", action.name) }
    }

    fun hasAnyMapping(ctx: Context, profile: String, keyCode: Int): Boolean =
        PressType.entries.any { getMapping(ctx, profile, keyCode, it) != ButtonAction.PASS_THROUGH }

    fun saveLastKeyCode(ctx: Context, keyCode: Int) {
        prefs(ctx).edit { putInt(KEY_LAST_CODE, keyCode) }
    }

    fun getLastKeyCode(ctx: Context): Int = prefs(ctx).getInt(KEY_LAST_CODE, -1)

    fun saveLastForegroundPkg(ctx: Context, pkg: String) {
        prefs(ctx).edit { putString(KEY_LAST_PKG, pkg) }
    }

    fun getLastForegroundPkg(ctx: Context): String =
        prefs(ctx).getString(KEY_LAST_PKG, "").orEmpty()
}
