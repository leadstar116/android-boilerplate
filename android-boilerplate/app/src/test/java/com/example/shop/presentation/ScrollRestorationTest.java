package com.example.shop.presentation;

import org.junit.Test;
import static org.junit.Assert.*;

public class ScrollRestorationTest {
    @Test public void requestsPagesUntilSavedRowIsAvailable(){
        assertTrue(ScrollRestoration.needsMore(42,20,true));
        assertTrue(ScrollRestoration.needsMore(42,40,true));
        assertFalse(ScrollRestoration.needsMore(42,43,true));
        assertFalse(ScrollRestoration.needsMore(42,20,false));
        assertFalse(ScrollRestoration.needsMore(-1,20,true));
    }
}
