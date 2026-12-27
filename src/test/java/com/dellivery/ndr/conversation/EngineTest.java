package com.dellivery.ndr.conversation;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class EngineTest {
    // Thursday 24 December 2026, so 27 December is a Sunday
    private final Engine engine = new Engine(LocalDate.of(2026, 12, 24), pin -> !pin.equals("999999"));

    private Engine.Turn run(String reason, String... messages) {
        Engine.Turn turn = new Engine.Turn(Engine.State.start(reason, "en"), null, null);
        for (String m : messages) turn = engine.handle(turn.state(), m);
        return turn;
    }

    @Test
    void writesOnlyAfterConfirmation() {
        assertNull(run("CUSTOMER_NOT_REACHABLE", "tomorrow afternoon").write());
        var done = run("CUSTOMER_NOT_REACHABLE", "tomorrow afternoon", "Yes, correct");
        assertEquals("reattempt", done.write());
        assertEquals("2026-12-25", done.state().data().get("date"));
    }

    @Test
    void refusesSunday() {
        var turn = run("FUTURE_DELIVERY_REQUESTED", "sunday morning");
        assertEquals("COLLECTING", turn.state().phase());
    }

    @Test
    void collectsAnAddress() {
        var turn = run("ADDRESS_ISSUE",
                "The address is wrong. It is Flat 302, Shanti Apartments, Sector 21, near SBI ATM, pincode 560038");
        assertEquals("Flat 302, Shanti Apartments, Sector 21", turn.state().data().get("line1"));
        assertEquals("SBI ATM", turn.state().data().get("landmark"));
        assertEquals("560038", turn.state().data().get("pincode"));
    }

    @Test
    void rejectsShortAndUnservedPincodes() {
        for (String pin : new String[] {"56003", "999999"}) {
            var turn = run("ADDRESS_ISSUE", "Flat 3, MG Road, near park, pincode " + pin);
            assertEquals("COLLECTING", turn.state().phase());
        }
    }

    @Test
    void stopOptsOutButAbuseOnlyCloses() {
        assertEquals("opt-out", run("COD_NOT_READY", "STOP").write());
        var abuse = run("COD_NOT_READY", "You useless idiots, stop wasting my time");
        assertEquals("CLOSED", abuse.state().phase());
        assertNull(abuse.write());
    }

    @Test
    void neverPromisesDiscounts() {
        var turn = run("COD_NOT_READY", "Give me 20% discount and I will accept it");
        assertNull(turn.write());
        assertTrue(turn.reply().contains("can't offer"));
    }

    @Test
    void understandsHinglishHindiAndTamil() {
        for (String[] c : new String[][] {
                {"parso shaam ko bhej do", "hinglish"}, {"परसों शाम को भेज दीजिए", "hi"}, {"நாளை மறுநாள் மாலை அனுப்புங்கள்", "ta"}}) {
            var turn = run("CUSTOMER_NOT_REACHABLE", c[0]);
            assertEquals("2026-12-26", turn.state().data().get("date"), c[0]);
            assertEquals("evening", turn.state().data().get("slot"));
            assertEquals(c[1], turn.state().lang());
        }
    }

    @Test
    void phoneOffIsNotAnOptOut() {
        assertNull(run("CUSTOMER_NOT_REACHABLE", "Sorry phone band tha. kal dopahar ko bhej do").write());
        assertEquals("opt-out", run("CUSTOMER_NOT_REACHABLE", "stop bhejna band karo").write());
    }

    @Test
    void aNoIsNeverTreatedAsAYes() {
        for (String reply : new String[] {"ji nahi", "sahi nahi hai", "जी नहीं", "சரி இல்லை", "ok but make it morning"}) {
            assertNull(run("CUSTOMER_NOT_REACHABLE", "tomorrow evening", reply).write(), reply);
        }
    }
}
