package mobos.kiosk.payments

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import mobos.kiosk.logic.payments.Payment
import mobos.kiosk.logic.payments.PaymentRecord

/**
 * On-phone database (SQLite file "kiosk.db", private to the app).
 *
 *  payments: every announced payment (kept [KEEP_DAYS] days) -> history screen, totals
 *  seen:     last [KEEP_SEEN] raw payment-app notifications / bank SMS, matched or not
 *            -> setup panel "Notifications seen", to fix the parser when an app changes wording
 *
 * Changing the schema: bump VERSION and add a step in onUpgrade. NEVER drop the payments table
 * in an upgrade (shops lose their history).
 */
class PaymentDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "kiosk.db", null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE payments (
            id INTEGER PRIMARY KEY AUTOINCREMENT, t INTEGER NOT NULL, amount REAL NOT NULL,
            source TEXT NOT NULL, payer TEXT, ref TEXT, test INTEGER NOT NULL DEFAULT 0)""")
        db.execSQL("CREATE INDEX payments_t ON payments(t)")
        db.execSQL("""CREATE TABLE seen (
            id INTEGER PRIMARY KEY AUTOINCREMENT, t INTEGER NOT NULL, pkg TEXT NOT NULL,
            title TEXT, body TEXT, ok INTEGER NOT NULL)""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1 is the first version. Future: if (oldVersion < 2) db.execSQL("ALTER TABLE payments ADD COLUMN ...")
    }

    fun insert(p: Payment, test: Boolean, time: Long = System.currentTimeMillis()): PaymentRecord {
        val v = ContentValues().apply {
            put("t", time); put("amount", p.amount); put("source", p.source)
            put("payer", p.payer); put("ref", p.ref); put("test", if (test) 1 else 0)
        }
        val id = writableDatabase.insert("payments", null, v)
        return PaymentRecord(id, time, p.amount, p.source, p.payer, test)
    }

    fun since(fromMillis: Long, limit: Int = 2000): List<PaymentRecord> {
        val out = ArrayList<PaymentRecord>()
        readableDatabase.rawQuery(
            "SELECT id,t,amount,source,payer,test FROM payments WHERE t >= ? ORDER BY t DESC LIMIT $limit",
            arrayOf(fromMillis.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(PaymentRecord(
                c.getLong(0), c.getLong(1), c.getDouble(2), c.getString(3),
                if (c.isNull(4)) null else c.getString(4), c.getInt(5) == 1))
        }
        return out
    }

    fun logSeen(pkg: String, title: String, body: String, ok: Boolean) {
        val db = writableDatabase
        db.insert("seen", null, ContentValues().apply {
            put("t", System.currentTimeMillis()); put("pkg", pkg)
            put("title", title.take(100)); put("body", body.take(300)); put("ok", if (ok) 1 else 0)
        })
        db.execSQL("DELETE FROM seen WHERE id NOT IN (SELECT id FROM seen ORDER BY id DESC LIMIT $KEEP_SEEN)")
    }

    data class Seen(val t: Long, val pkg: String, val title: String, val body: String, val ok: Boolean)

    fun seen(): List<Seen> {
        val out = ArrayList<Seen>()
        readableDatabase.rawQuery("SELECT t,pkg,title,body,ok FROM seen ORDER BY id DESC", null).use { c ->
            while (c.moveToNext()) out.add(Seen(c.getLong(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getInt(4) == 1))
        }
        return out
    }

    fun trim() {
        writableDatabase.execSQL("DELETE FROM payments WHERE t < ?", arrayOf(System.currentTimeMillis() - KEEP_DAYS * 86_400_000L))
    }

    fun clearAll() {
        writableDatabase.execSQL("DELETE FROM payments")
        writableDatabase.execSQL("DELETE FROM seen")
    }

    companion object {
        private const val VERSION = 1
        const val KEEP_DAYS = 180L
        const val KEEP_SEEN = 40

        @Volatile private var instance: PaymentDb? = null
        fun get(ctx: Context): PaymentDb =
            instance ?: synchronized(this) { instance ?: PaymentDb(ctx.applicationContext).also { instance = it } }
    }
}
