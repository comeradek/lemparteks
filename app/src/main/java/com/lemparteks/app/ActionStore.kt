package com.lemparteks.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class CustomAction(
    val id: Long,
    val name: String,
    val icon: String,
    val template: String,
    val fallbackUrl: String?,
    val sortOrder: Int,
    val trustedScheme: Boolean,
    val isDefault: Boolean,
    val enabled: Boolean = true,
    /** "google" / "youtube" untuk aksi bawaan, null untuk Custom Action. */
    val defaultKey: String? = null,
    /** "custom" untuk Custom Action, "quicklaunch" untuk peluncur app. */
    val type: String = "custom",
    /** Nama paket app tujuan untuk Quicklaunch. */
    val packageName: String? = null,
    /** Package browser tujuan Custom Action, null = default Android. */
    val targetPackage: String? = null
) {
    val isQuicklaunch: Boolean get() = type == "quicklaunch"
}

/**
 * Penyimpanan Action memakai SQLite bawaan Android.
 * Tanpa Room supaya APK tetap sangat ringan.
 */
class ActionStore(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE actions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                icon TEXT NOT NULL,
                template TEXT NOT NULL,
                fallback_url TEXT,
                sort_order INTEGER NOT NULL,
                trusted_scheme INTEGER NOT NULL DEFAULT 0,
                is_default INTEGER NOT NULL DEFAULT 0,
                enabled INTEGER NOT NULL DEFAULT 1,
                default_key TEXT,
                type TEXT NOT NULL DEFAULT 'custom',
                package_name TEXT,
                target_package TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Migrasi tanpa menghapus data user.
        if (oldVersion < 5) {
            try {
                db.execSQL("ALTER TABLE actions ADD COLUMN target_package TEXT")
            } catch (e: Exception) {
                // Kolom mungkin sudah ada; abaikan.
            }
        }
        if (oldVersion < 2) {
            try {
                db.execSQL(
                    "ALTER TABLE actions ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1"
                )
            } catch (e: Exception) {
                // Kolom mungkin sudah ada; abaikan.
            }
        }
        if (oldVersion < 4) {
            try {
                db.execSQL(
                    "ALTER TABLE actions ADD COLUMN type TEXT NOT NULL DEFAULT 'custom'"
                )
            } catch (e: Exception) {
                // Kolom mungkin sudah ada; abaikan.
            }
            try {
                db.execSQL("ALTER TABLE actions ADD COLUMN package_name TEXT")
            } catch (e: Exception) {
                // Kolom mungkin sudah ada; abaikan.
            }
        }
        if (oldVersion < 3) {
            try {
                db.execSQL("ALTER TABLE actions ADD COLUMN default_key TEXT")
            } catch (e: Exception) {
                // Kolom mungkin sudah ada; abaikan.
            }
            try {
                db.execSQL(
                    "UPDATE actions SET default_key = 'google' WHERE is_default = 1"
                )
            } catch (e: Exception) {
                // Abaikan, seed akan memastikan aksi bawaan ada.
            }
        }
    }

    /**
     * Seed aksi bawaan Google + YouTube, masing-masing hanya sekali.
     * Instalasi lama yang sudah punya Google akan ditambahi YouTube sekali;
     * jika user menghapus/menonaktifkannya, tidak dibuat ulang.
     */
    fun seedIfNeeded() {
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_SEEDED, false)) {
            if (list().isEmpty()) insertDefaultGoogle()
            prefs.edit().putBoolean(KEY_SEEDED, true).apply()
        }
        if (!prefs.getBoolean(KEY_SEEDED_YOUTUBE, false)) {
            if (list().none { it.defaultKey == "youtube" }) insertDefaultYouTube()
            prefs.edit().putBoolean(KEY_SEEDED_YOUTUBE, true).apply()
        }
    }

    /** Pulihkan Google jika pernah dihapus. Mengembalikan true jika ditambahkan. */
    fun restoreDefault(): Boolean {
        if (list().any { it.isDefault }) return false
        insertDefaultGoogle()
        return true
    }

    private fun insertDefaultGoogle() {
        insert(
            name = "Google",
            icon = "\uD83C\uDF10",
            template = "https://www.google.com/search?q={encoded}",
            fallbackUrl = null,
            defaultKey = "google"
        )
    }

    private fun insertDefaultYouTube() {
        insert(
            name = "YouTube",
            icon = "\u25B6\uFE0F",
            template = "https://www.youtube.com/results?search_query={encoded}",
            fallbackUrl = null,
            defaultKey = "youtube"
        )
    }

    fun list(): List<CustomAction> {
        val result = mutableListOf<CustomAction>()
        readableDatabase.query(
            "actions", null, null, null, null, null, "sort_order ASC, id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    CustomAction(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                        icon = cursor.getString(cursor.getColumnIndexOrThrow("icon")),
                        template = cursor.getString(cursor.getColumnIndexOrThrow("template")),
                        fallbackUrl = cursor.getString(
                            cursor.getColumnIndexOrThrow("fallback_url")
                        ),
                        sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow("sort_order")),
                        trustedScheme = cursor.getInt(
                            cursor.getColumnIndexOrThrow("trusted_scheme")
                        ) == 1,
                        isDefault = cursor.getInt(
                            cursor.getColumnIndexOrThrow("is_default")
                        ) == 1,
                        enabled = cursor.getColumnIndex("enabled").let { idx ->
                            idx < 0 || cursor.getInt(idx) == 1
                        },
                        defaultKey = cursor.getColumnIndex("default_key").let { idx ->
                            if (idx < 0) null else cursor.getString(idx)
                        },
                        type = cursor.getColumnIndex("type").let { idx ->
                            if (idx < 0) "custom" else cursor.getString(idx) ?: "custom"
                        },
                        packageName = cursor.getColumnIndex("package_name").let { idx ->
                            if (idx < 0) null else cursor.getString(idx)
                        },
                        targetPackage = cursor.getColumnIndex("target_package").let { idx ->
                            if (idx < 0) null else cursor.getString(idx)
                        }
                    )
                )
            }
        }
        return result
    }

    fun insert(
        name: String,
        icon: String,
        template: String,
        fallbackUrl: String?,
        isDefault: Boolean = false,
        defaultKey: String? = null,
        targetPackage: String? = null
    ): Long {
        val now = System.currentTimeMillis()
        val nextOrder = (list().maxOfOrNull { it.sortOrder } ?: -1) + 1
        val values = ContentValues().apply {
            put("name", name)
            put("icon", icon)
            put("template", template)
            put("fallback_url", fallbackUrl)
            put("sort_order", nextOrder)
            put("trusted_scheme", 0)
            put("is_default", if (isDefault || defaultKey != null) 1 else 0)
            put("enabled", 1)
            put("default_key", defaultKey)
            put("target_package", targetPackage)
            put("created_at", now)
            put("updated_at", now)
        }
        return writableDatabase.insert("actions", null, values)
    }

    fun update(
        id: Long,
        name: String,
        icon: String,
        template: String,
        fallbackUrl: String?,
        trustedScheme: Boolean,
        targetPackage: String? = null
    ) {
        val values = ContentValues().apply {
            put("name", name)
            put("icon", icon)
            put("template", template)
            put("fallback_url", fallbackUrl)
            put("trusted_scheme", if (trustedScheme) 1 else 0)
            put("target_package", targetPackage)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("actions", values, "id = ?", arrayOf(id.toString()))
    }

    fun insertQuicklaunch(name: String, packageName: String): Long {
        val now = System.currentTimeMillis()
        val nextOrder = (list().maxOfOrNull { it.sortOrder } ?: -1) + 1
        val values = ContentValues().apply {
            put("name", name)
            put("icon", "\uD83D\uDE80")
            put("template", "")
            put("fallback_url", null as String?)
            put("sort_order", nextOrder)
            put("trusted_scheme", 0)
            put("is_default", 0)
            put("enabled", 1)
            put("default_key", null as String?)
            put("type", "quicklaunch")
            put("package_name", packageName)
            put("created_at", now)
            put("updated_at", now)
        }
        return writableDatabase.insert("actions", null, values)
    }

    fun rename(id: Long, name: String) {
        val values = ContentValues().apply {
            put("name", name)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("actions", values, "id = ?", arrayOf(id.toString()))
    }

    fun setTrusted(id: Long, trusted: Boolean) {
        val values = ContentValues().apply {
            put("trusted_scheme", if (trusted) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("actions", values, "id = ?", arrayOf(id.toString()))
    }

    fun setEnabled(id: Long, enabled: Boolean) {
        val values = ContentValues().apply {
            put("enabled", if (enabled) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("actions", values, "id = ?", arrayOf(id.toString()))
    }

    fun delete(id: Long) {
        writableDatabase.delete("actions", "id = ?", arrayOf(id.toString()))
    }

    /** Tukar urutan dengan tetangga. direction -1 naik, +1 turun. */
    fun move(id: Long, direction: Int) {
        val all = list()
        val self = all.firstOrNull { it.id == id } ?: return
        val actions = all.filter { it.isQuicklaunch == self.isQuicklaunch }
        val index = actions.indexOfFirst { it.id == id }
        if (index < 0) return
        val target = index + direction
        if (target !in actions.indices) return
        val a = actions[index]
        val b = actions[target]
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Pakai urutan indeks sebagai sort_order baru supaya selalu rapat.
            val reordered = actions.toMutableList()
            reordered[index] = b
            reordered[target] = a
            val groupOrders = actions.map { it.sortOrder }.sorted()
            reordered.forEachIndexed { i, action ->
                val values = ContentValues().apply {
                    put("sort_order", groupOrders[i])
                }
                db.update("actions", values, "id = ?", arrayOf(action.id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Tukar dengan tetangga aktif dalam grup yang sama. */
    fun swapEnabled(id: Long, offset: Int) {
        val all = list().filter { it.enabled }
        val self = all.firstOrNull { it.id == id } ?: return
        val group = all.filter { it.isQuicklaunch == self.isQuicklaunch }
        val index = group.indexOfFirst { it.id == id }
        val target = index + offset
        if (index < 0 || target !in group.indices) return
        val reordered = group.toMutableList()
        reordered[index] = group[target]
        reordered[target] = group[index]
        val orders = group.map { it.sortOrder }.sorted()
        val db = writableDatabase
        db.beginTransaction()
        try {
            reordered.forEachIndexed { i, action ->
                val values = ContentValues().apply { put("sort_order", orders[i]) }
                db.update("actions", values, "id = ?", arrayOf(action.id.toString()))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    companion object {
        private const val DB_NAME = "lemparteks.db"
        private const val DB_VERSION = 5
        private const val PREFS = "lemparteks_prefs"
        private const val KEY_SEEDED = "seeded_v1"
        private const val KEY_SEEDED_YOUTUBE = "seeded_youtube_v1"
    }
}
