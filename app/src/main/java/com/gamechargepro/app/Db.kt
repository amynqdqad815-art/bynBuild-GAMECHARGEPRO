package com.gamechargepro.app

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Base64
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object DB { lateinit var h: Db }

object Sec {
    fun salt(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return Base64.encodeToString(b, Base64.NO_WRAP)
    }

    fun hash(p: String, salt: String): String {
        val spec = PBEKeySpec(p.toCharArray(), Base64.decode(salt, Base64.NO_WRAP), 60000, 256)
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.encodeToString(k, Base64.NO_WRAP)
    }

    fun same(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
}

class Game(val id: Long, val name: String, val emoji: String, val image: String, val visible: Boolean)
class Pkg(val id: Long, val gameId: Long, val label: String, val price: Int, val cost: Int, val visible: Boolean)
class User(val id: Long, val name: String, val phone: String, val banned: Boolean, val created: Long)
class Order(
    val id: Long, val code: String, val userId: Long, val game: String, val pkg: String,
    val price: Int, val cost: Int, val playerId: String, val method: String, val proof: String,
    val status: String, val note: String, val created: Long
)
class PayMethod(val id: Long, val name: String, val info: String, val enabled: Boolean)
class Notice(val id: Long, val text: String, val created: Long)
class Stats(val sales: Int, val profit: Int, val total: Int, val done: Int, val rej: Int, val todo: Int)

class Db(private val ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "gcp.db", null, 1) {

    fun dbFile(): File = ctx.getDatabasePath("gcp.db")

    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE games(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, emoji TEXT, image TEXT DEFAULT '', visible INTEGER DEFAULT 1)")
        d.execSQL("CREATE TABLE packages(id INTEGER PRIMARY KEY AUTOINCREMENT, game_id INTEGER, label TEXT NOT NULL, price INTEGER, cost INTEGER, visible INTEGER DEFAULT 1)")
        d.execSQL("CREATE TABLE users(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, phone TEXT UNIQUE, salt TEXT, hash TEXT, banned INTEGER DEFAULT 0, created INTEGER)")
        d.execSQL("CREATE TABLE orders(id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT UNIQUE, user_id INTEGER, game TEXT, pkg TEXT, price INTEGER, cost INTEGER, player_id TEXT, method TEXT, proof TEXT DEFAULT '', status TEXT, note TEXT DEFAULT '', created INTEGER, updated INTEGER)")
        d.execSQL("CREATE TABLE pay_methods(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, info TEXT DEFAULT '', enabled INTEGER DEFAULT 0)")
        d.execSQL("CREATE TABLE settings(k TEXT PRIMARY KEY, v TEXT)")
        d.execSQL("CREATE TABLE notices(id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT, created INTEGER)")
        seed(d)
    }

    override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {}

    // Example catalogue: the owner edits names, packages and prices from the admin panel.
    private fun seed(d: SQLiteDatabase) {
        val data = listOf(
            Triple("Free Fire Diamonds", "💎", listOf("110 Diamonds" to 250, "231 Diamonds" to 500, "583 Diamonds" to 1200, "1188 Diamonds" to 2400)),
            Triple("PUBG Mobile UC", "🔫", listOf("60 UC" to 200, "325 UC" to 1000, "660 UC" to 2000, "1800 UC" to 5000)),
            Triple("Mobile Legends Diamonds", "⚔️", listOf("86 Diamonds" to 300, "172 Diamonds" to 600, "429 Diamonds" to 1400)),
            Triple("Roblox Robux", "🧱", listOf("400 Robux" to 700, "800 Robux" to 1400, "1700 Robux" to 2800)),
            Triple("Call of Duty Mobile CP", "🎯", listOf("80 CP" to 250, "400 CP" to 1000, "800 CP" to 2000)),
            Triple("FC Mobile Points", "⚽", listOf("100 FC Points" to 300, "500 FC Points" to 1400, "1000 FC Points" to 2700))
        )
        for ((name, emoji, packs) in data) {
            val gid = d.insert("games", null, ContentValues().apply { put("name", name); put("emoji", emoji) })
            for ((l, p) in packs) {
                d.insert("packages", null, ContentValues().apply {
                    put("game_id", gid); put("label", l); put("price", p); put("cost", p * 85 / 100)
                })
            }
        }
        for (m in listOf("BaridiMob", "CCP", "Mandat postal / التحويل البريدي")) {
            d.insert("pay_methods", null, ContentValues().apply { put("name", m) })
        }
        d.execSQL("INSERT INTO settings(k,v) VALUES('store_name','GAME CHARGE PRO')")
    }

    private fun <T> list(sql: String, args: Array<String>? = null, f: (Cursor) -> T): List<T> {
        val out = ArrayList<T>()
        readableDatabase.rawQuery(sql, args).use { c -> while (c.moveToNext()) out.add(f(c)) }
        return out
    }

    private fun idArg(id: Long) = arrayOf(id.toString())
    private fun b(v: Boolean) = if (v) 1 else 0

    // ---------- games ----------
    private fun mapGame(c: Cursor) = Game(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "🎮", c.getString(3) ?: "", c.getInt(4) == 1)

    fun games(all: Boolean = true): List<Game> =
        list("SELECT id,name,emoji,image,visible FROM games" + (if (all) "" else " WHERE visible=1") + " ORDER BY id") { mapGame(it) }

    fun gameById(id: Long): Game? = games().firstOrNull { it.id == id }

    fun saveGame(id: Long, name: String, emoji: String, image: String, visible: Boolean) {
        val v = ContentValues().apply { put("name", name); put("emoji", emoji); put("image", image); put("visible", b(visible)) }
        if (id == 0L) writableDatabase.insert("games", null, v) else writableDatabase.update("games", v, "id=?", idArg(id))
    }

    fun deleteGame(id: Long) {
        writableDatabase.delete("packages", "game_id=?", idArg(id))
        writableDatabase.delete("games", "id=?", idArg(id))
    }

    // ---------- packages ----------
    private fun mapPkg(c: Cursor) = Pkg(c.getLong(0), c.getLong(1), c.getString(2) ?: "", c.getInt(3), c.getInt(4), c.getInt(5) == 1)

    fun pkgs(gid: Long, onlyVisible: Boolean): List<Pkg> =
        list("SELECT id,game_id,label,price,cost,visible FROM packages WHERE game_id=?" + (if (onlyVisible) " AND visible=1" else "") + " ORDER BY price", idArg(gid)) { mapPkg(it) }

    fun pkg(id: Long): Pkg? =
        list("SELECT id,game_id,label,price,cost,visible FROM packages WHERE id=?", idArg(id)) { mapPkg(it) }.firstOrNull()

    fun savePkg(id: Long, gid: Long, label: String, price: Int, cost: Int, visible: Boolean) {
        val v = ContentValues().apply { put("game_id", gid); put("label", label); put("price", price); put("cost", cost); put("visible", b(visible)) }
        if (id == 0L) writableDatabase.insert("packages", null, v) else writableDatabase.update("packages", v, "id=?", idArg(id))
    }

    fun deletePkg(id: Long) { writableDatabase.delete("packages", "id=?", idArg(id)) }

    // ---------- users ----------
    private val uCols = "id,name,phone,banned,created"
    private fun mapUser(c: Cursor) = User(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getInt(3) == 1, c.getLong(4))

    fun users(): List<User> = list("SELECT $uCols FROM users ORDER BY id DESC") { mapUser(it) }
    fun user(id: Long): User? = list("SELECT $uCols FROM users WHERE id=?", idArg(id)) { mapUser(it) }.firstOrNull()

    /** returns new user id, or -1 if the phone number already exists */
    fun register(name: String, phone: String, pass: String): Long {
        val s = Sec.salt()
        val v = ContentValues().apply {
            put("name", name); put("phone", phone); put("salt", s); put("hash", Sec.hash(pass, s))
            put("created", System.currentTimeMillis())
        }
        return writableDatabase.insert("users", null, v)
    }

    fun login(phone: String, pass: String): User? {
        val r = list("SELECT $uCols,salt,hash FROM users WHERE phone=?", arrayOf(phone)) {
            Triple(mapUser(it), it.getString(5) ?: "", it.getString(6) ?: "")
        }.firstOrNull() ?: return null
        return if (Sec.same(Sec.hash(pass, r.second), r.third)) r.first else null
    }

    fun setBan(id: Long, banned: Boolean) {
        writableDatabase.update("users", ContentValues().apply { put("banned", b(banned)) }, "id=?", idArg(id))
    }

    // ---------- orders ----------
    private val oCols = "id,code,user_id,game,pkg,price,cost,player_id,method,proof,status,note,created"
    private fun mapOrder(c: Cursor) = Order(
        c.getLong(0), c.getString(1) ?: "", c.getLong(2), c.getString(3) ?: "", c.getString(4) ?: "",
        c.getInt(5), c.getInt(6), c.getString(7) ?: "", c.getString(8) ?: "", c.getString(9) ?: "",
        c.getString(10) ?: "", c.getString(11) ?: "", c.getLong(12)
    )

    fun orders(uid: Long = 0L, status: String? = null): List<Order> {
        val w = ArrayList<String>()
        val a = ArrayList<String>()
        if (uid != 0L) { w.add("user_id=?"); a.add(uid.toString()) }
        if (status != null) { w.add("status=?"); a.add(status) }
        val where = if (w.isEmpty()) "" else " WHERE " + w.joinToString(" AND ")
        return list("SELECT $oCols FROM orders$where ORDER BY id DESC", a.toTypedArray()) { mapOrder(it) }
    }

    fun order(id: Long): Order? = list("SELECT $oCols FROM orders WHERE id=?", idArg(id)) { mapOrder(it) }.firstOrNull()

    fun createOrder(u: User, p: Pkg, gameName: String, playerId: String, method: String, proof: String): Order? {
        var code = ""
        do {
            code = "GCP-" + (100000..999999).random()
        } while (list("SELECT 1 FROM orders WHERE code=?", arrayOf(code)) { 1 }.isNotEmpty())
        val now = System.currentTimeMillis()
        val v = ContentValues().apply {
            put("code", code); put("user_id", u.id); put("game", gameName); put("pkg", p.label)
            put("price", p.price); put("cost", p.cost); put("player_id", playerId); put("method", method)
            put("proof", proof); put("status", if (proof.isEmpty()) St.PENDING else St.REVIEW)
            put("created", now); put("updated", now)
        }
        val id = writableDatabase.insert("orders", null, v)
        return if (id > 0) order(id) else null
    }

    fun setStatus(id: Long, status: String, note: String) {
        val v = ContentValues().apply { put("status", status); put("note", note); put("updated", System.currentTimeMillis()) }
        writableDatabase.update("orders", v, "id=?", idArg(id))
    }

    fun setNote(id: Long, note: String) {
        writableDatabase.update("orders", ContentValues().apply { put("note", note) }, "id=?", idArg(id))
    }

    /** the customer attaches/replaces payment proof: Pending -> Payment Review */
    fun setProof(id: Long, path: String) {
        val o = order(id) ?: return
        val v = ContentValues().apply {
            put("proof", path)
            if (o.status == St.PENDING) put("status", St.REVIEW)
            put("updated", System.currentTimeMillis())
        }
        writableDatabase.update("orders", v, "id=?", idArg(id))
    }

    fun stats(): Stats {
        val d = readableDatabase
        fun one(sql: String): Int = d.rawQuery(sql, null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        return Stats(
            one("SELECT COALESCE(SUM(price),0) FROM orders WHERE status='Completed'"),
            one("SELECT COALESCE(SUM(price-cost),0) FROM orders WHERE status='Completed'"),
            one("SELECT COUNT(*) FROM orders"),
            one("SELECT COUNT(*) FROM orders WHERE status='Completed'"),
            one("SELECT COUNT(*) FROM orders WHERE status='Rejected'"),
            one("SELECT COUNT(*) FROM orders WHERE status IN ('Payment Review','Paid','Processing')")
        )
    }

    // ---------- payment methods ----------
    private fun mapMethod(c: Cursor) = PayMethod(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getInt(3) == 1)

    fun methods(onlyEnabled: Boolean): List<PayMethod> =
        list("SELECT id,name,info,enabled FROM pay_methods" + (if (onlyEnabled) " WHERE enabled=1" else "") + " ORDER BY id") { mapMethod(it) }

    fun saveMethod(id: Long, name: String, info: String, enabled: Boolean) {
        val v = ContentValues().apply { put("name", name); put("info", info); put("enabled", b(enabled)) }
        if (id == 0L) writableDatabase.insert("pay_methods", null, v) else writableDatabase.update("pay_methods", v, "id=?", idArg(id))
    }

    fun deleteMethod(id: Long) { writableDatabase.delete("pay_methods", "id=?", idArg(id)) }

    // ---------- settings ----------
    fun get(k: String, def: String = ""): String =
        list("SELECT v FROM settings WHERE k=?", arrayOf(k)) { it.getString(0) ?: "" }.firstOrNull() ?: def

    fun put(k: String, v: String) {
        writableDatabase.execSQL("INSERT OR REPLACE INTO settings(k,v) VALUES(?,?)", arrayOf<Any>(k, v))
    }

    // ---------- notices ----------
    fun notices(): List<Notice> =
        list("SELECT id,text,created FROM notices ORDER BY id DESC LIMIT 50") { Notice(it.getLong(0), it.getString(1) ?: "", it.getLong(2)) }

    fun addNotice(t: String) {
        writableDatabase.insert("notices", null, ContentValues().apply { put("text", t); put("created", System.currentTimeMillis()) })
    }

    fun deleteNotice(id: Long) { writableDatabase.delete("notices", "id=?", idArg(id)) }

    fun unseenNotices(): Int = notices().count { it.id > Prefs.seenNotice }
}
