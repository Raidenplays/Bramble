package ca.itsraiden.bramble.messenger

import org.junit.Assert.*
import org.junit.Test

class PlacesTest {
    @Test fun googlesOwnPagesStay() {
        for (u in listOf(Places.HOME, Places.SIGN_IN, "https://accounts.google.com/v3/signin/identifier?x=1", "https://accounts.google.ca/accounts/SetSID", "https://accounts.youtube.com/accounts/SetSID", "about:blank")) assertTrue(u, Places.stays(u, Places.SIGN_IN))
    }
    @Test fun linksInMessagesLeave() {
        for (u in listOf("https://example.com/", "http://messages.google.com/web", "https://messages.google.com.evil.com/web", "https://accounts.google.com.evil.com/", "https://evil.com/?u=https://accounts.google.com", "https://accounts.google.evil/", "https://www.google.com/search?q=a", "https://user@evil.com/", "javascript:alert(1)", "file:///etc/hosts", "data:text/html,x")) assertFalse(u, Places.stays(u, Places.HOME))
    }
    @Test fun onlyOrdinaryLinksAreHandedOn() {
        for (u in listOf("https://example.com", "tel:9025550142", "mailto:a@b.c")) assertTrue(u, Places.opensOutside(u))
        for (u in listOf("intent://x#Intent;end", "file:///data", "content://x", "javascript:1", "about:config")) assertFalse(u, Places.opensOutside(u))
    }
    @Test fun screensThatMeanLinked() { assertTrue(Screen("list").linked); assertTrue(Screen("chat").linked); assertFalse(Screen("signin").linked); assertFalse(Screen("google").linked); assertFalse(Screen().linked) }
}
