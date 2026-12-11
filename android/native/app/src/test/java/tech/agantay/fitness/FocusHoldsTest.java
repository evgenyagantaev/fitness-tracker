package tech.agantay.fitness;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FocusHoldsTest {
    @Test public void openHoldKeepsFocusUntilReleasedAndTailEnds() {
        FocusHolds h = new FocusHolds();
        h.acquire("speech");
        assertTrue(h.prune(10_000));
        assertEquals(FocusHolds.OPEN, h.nextDeadlineIn(10_000));
        h.release("speech", 10_000, 1_500);
        assertTrue(h.prune(11_400));
        assertFalse(h.prune(11_500));
    }

    @Test public void nextPhraseInsideTailContinuesSamePause() {
        FocusHolds h = new FocusHolds();
        h.acquire("speech"); h.release("speech", 0, 1_500);
        h.acquire("speech");                 // next event phrase 1.2 s later
        assertTrue(h.prune(1_200));
        assertTrue(h.prune(5_000));          // still speaking: open-ended
        h.release("speech", 5_000, 1_500);
        assertFalse(h.prune(6_500));
    }

    @Test public void countdownNumbersOneSecondApartAreOnePause() {
        FocusHolds h = new FocusHolds();
        long t = 3_000;
        for (int n = 5; n >= 1; n--, t += 1_000) {
            h.holdFor("rep", t, 600 + 3_000);
            assertTrue("held at " + t, h.prune(t + 999));
        }
        h.holdFor("beep", 8_000, 900);
        assertTrue(h.prune(9_000));
        assertFalse(h.prune(7_000 + 3_600 + 1));   // 3.6 s after «один» nothing holds
    }

    @Test public void holdForNeverShortensAndSpeakersCombine() {
        FocusHolds h = new FocusHolds();
        h.holdFor("rep", 0, 5_000);
        h.holdFor("rep", 1_000, 1_000);      // shorter: ignored
        assertEquals(4_000, h.nextDeadlineIn(1_000));
        h.acquire("speech");
        h.drop("rep");
        assertTrue(h.prune(9_000));
        h.release("speech", 9_000, 0);
        assertFalse(h.prune(9_000));
        h.release("nobody", 0, 1_000);       // releasing an unknown key does nothing
        assertFalse(h.any());
    }
}
