package uz.qarzdaftari

import android.content.Intent
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SmokeTest {
    @Test fun flow() {
        val ctx = RuntimeEnvironment.getApplication()
        val db = Db(ctx)
        val id = db.save(0, 0, "Akmal", "+998901234567", 500_000, "UZS", Ui.dayStart(), Ui.dayStart() - 86_400_000L, "test")
        db.addPayment(id, 200_000, System.currentTimeMillis(), "")
        assertEquals(300_000L, db.get(id)!!.remaining)
        assertTrue(!db.get(id)!!.closed)
        Robolectric.buildActivity(MainActivity::class.java).setup()
        Robolectric.buildActivity(DebtActivity::class.java, Intent(ctx, DebtActivity::class.java).putExtra("id", id)).setup()
        Reminder.check(ctx)
        db.addPayment(id, 300_000, System.currentTimeMillis(), "")
        assertTrue(db.get(id)!!.closed)
        Robolectric.buildActivity(MainActivity::class.java).setup()
    }
}
