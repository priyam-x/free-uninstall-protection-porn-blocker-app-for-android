package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SocialsTest {
    private val all = Social.values().toSet()
    private val yt = "com.google.android.youtube"

    @Test fun shortsPlayerIdIsFound() =
        assertEquals(Social.YT_SHORTS, Socials.onScreen(yt, null, listOf("toolbar", "reel_player_page_container"), emptyList(), all))

    @Test fun shortsTabSelectedIsFound() =
        assertEquals(Social.YT_SHORTS, Socials.onScreen(yt, null, emptyList(), listOf("Shorts, tab 2 of 5"), all))

    @Test fun normalYoutubeVideoIsNotBlocked() =
        assertNull(Socials.onScreen(yt, null, listOf("watch_player", "video_title"), listOf("Home"), all))

    @Test fun textThatOnlyStartsWithTheTabNameIsNotATab() =
        assertNull(Socials.onScreen(yt, null, emptyList(), listOf("Shorts remixing this video"), all))

    @Test fun onlyChosenOnesAreBlocked() =
        assertNull(Socials.onScreen(yt, null, listOf("reel_recycler"), emptyList(), setOf(Social.IG_REELS)))

    @Test fun reelsInInstagramButNotInYoutube() {
        assertEquals(Social.IG_REELS, Socials.onScreen("com.instagram.android", null, listOf("clips_viewer_view_pager"), emptyList(), all))
        assertNull(Socials.onScreen(yt, null, listOf("clips_viewer_view_pager"), emptyList(), all))
    }

    @Test fun whatsappStatusByActivity() =
        assertEquals(Social.WA_STATUS, Socials.onScreen("com.whatsapp", "com.whatsapp.status.playback.StatusPlaybackActivity", emptyList(), emptyList(), all))

    @Test fun whatsappChatsStayOpen() =
        assertNull(Socials.onScreen("com.whatsapp", "com.whatsapp.Conversation", listOf("conversation_text"), listOf("Chats"), all))

    @Test fun withoutTheScreenGuardOnlyPagesOfTheirOwnAreFound() {
        assertEquals(Social.WA_STATUS, Socials.byPageName("com.whatsapp", "com.whatsapp.status.playback.StatusPlaybackActivity", all))
        assertEquals(Social.FB_REELS, Socials.byPageName("com.facebook.katana", "com.facebook.FbShortsViewerActivity", all))
        assertNull(Socials.byPageName("com.whatsapp", "com.whatsapp.HomeActivity", all))
        assertNull(Socials.byPageName("com.whatsapp", "com.whatsapp.status.playback.StatusPlaybackActivity", setOf(Social.YT_SHORTS)))
        assertNull(Socials.byPageName("com.instagram.android", "com.instagram.mainactivity.InstagramMainActivity", all))
        assertNull(Socials.byPageName(null, null, all))
        assertEquals(setOf(Social.FB_REELS, Social.WA_STATUS), all.filter { it.withoutGuard }.toSet())
    }

    @Test fun browserAddresses() {
        assertEquals(Social.YT_SHORTS, Socials.inUrl("m.youtube.com/shorts/abc123", all))
        assertEquals(Social.IG_REELS, Socials.inUrl("https://www.instagram.com/reels/", all))
        assertNull(Socials.inUrl("youtube.com/watch?v=abc", all))
        assertNull(Socials.inUrl("m.youtube.com/shorts/abc", setOf(Social.FB_REELS)))
    }

    @Test fun homeFeedAndBottomBarStayOpen() {
        assertNull(Socials.onScreen(yt, null, listOf("shorts_shelf", "pivot_bar"), listOf("Home"), all))
        assertNull(Socials.onScreen("com.instagram.android", null, listOf("clips_tab", "feed_tab"), listOf("Home"), all))
        assertNull(Socials.onScreen("com.facebook.katana", null, listOf("reels_tray"), listOf("Home, tab 1 of 6"), all))
    }

    @Test fun keysParse() =
        assertEquals(setOf(Social.YT_SHORTS, Social.WA_STATUS), Socials.parse(listOf("yt", "wa", "junk")))

    @Test fun socialsAreSavedAndOnlyAdded() {
        val s = Lock.newDateLock(0, 1440, Level.STANDARD, emptyList(), emptyList())!!.copy(socials = listOf("yt"))
        val back = StateText.parse(StateText.write(s))!!
        assertEquals(listOf("yt"), back.socials)
        val r = Lock.apply(back, Change(addSocials = listOf("yt", "ig", "bad")), 0)
        assertEquals(listOf("yt", "ig"), r.state.socials)
    }
}
