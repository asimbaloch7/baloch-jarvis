package com.balochcoder.assistant.domain

import org.junit.Assert.*
import org.junit.Test

class NaturalVoiceTest {
    private fun action(text:String,current:Boolean=false)=NaturalVoice.parse(text,current)?.actions
    @Test fun leaveGoogle() {
        for(text in listOf("Get out from Google","Get out of Chrome","Could you get me out of YouTube?","Leave WhatsApp","Minimize this app"))
            assertEquals(text,listOf(VoiceAction.Navigate.HOME),action(text))
    }
    @Test fun returnToJarvis() {
        for(text in listOf("Come back to Jarvis","Take me back to the assistant","Go back to Baloch Jarvis","Switch back to Jarvis"))
            assertEquals(text,listOf(VoiceAction.Navigate.ASSISTANT),action(text))
    }
    @Test fun openAndSearchWhatsApp() {
        for(text in listOf("Open WhatsApp and inside WhatsApp search for Asim","Open WhatsApp and search for Asim","Open WhatsApp then find Asim","Find Asim in WhatsApp","Search WhatsApp for Asim","Search in WhatsApp for Asim","Search for Asim inside WhatsApp","Inside WhatsApp look for Asim","Could you open WhatsApp and look for Asim please?"))
            assertEquals(text,listOf(VoiceAction.Search("WhatsApp","Asim")),action(text))
    }
    @Test fun activeAppSearch() {
        for(text in listOf("Find Asim","Search for Asim","Search here for Asim","Search in this app for Asim","Look up Asim"))
            assertEquals(text,listOf(VoiceAction.Search(null,"Asim")),action(text,true))
        assertNull(action("Search for Asim"))
    }
    @Test fun explicitWebSearch() {
        assertEquals(listOf(VoiceAction.Search("Google","coding")),action("Open Google and search for coding"))
        assertEquals(listOf(VoiceAction.Search("YouTube","Python DSA")),action("Look for Python DSA on YouTube"))
        assertEquals(DeviceCommand.Engine.YOUTUBE,NaturalVoice.webEngine("YouTube"))
        assertNull(NaturalVoice.webEngine("WhatsApp"))
    }
    @Test fun appLaunchAliases() {
        assertEquals(listOf(VoiceAction.Open("YouTube")),action("switch over to YouTube"))
        assertEquals(listOf(VoiceAction.Open("WhatsApp")),action("Bring up the WhatsApp app"))
    }
    @Test fun sequence() {
        assertEquals(listOf(VoiceAction.Navigate.HOME,VoiceAction.Open("YouTube")),action("Get out from Google and open YouTube"))
        assertEquals(listOf(VoiceAction.Navigate.HOME,VoiceAction.Search("WhatsApp","Asim")),action("Go home then find Asim in WhatsApp"))
    }
    @Test fun knownAmbiguityOrActionBoundary() {
        assertNull(action("Open WhatsApp and inside Telegram search for Asim"))
        assertNull(action("Open WhatsApp and search for Asim then send a message"))
        assertNull(action("Search for my API key in WhatsApp"))
        assertNull(action("Open WhatsApp then search for Asim then tap send"))
        assertNull(action("Close all tabs"))
    }
    @Test fun navigationDoesNotReinterpretExistingCommands() {
        assertEquals(SystemCommand.Navigation.CLOSE_ALL_TABS,SystemCommands.parse("close every tab"))
        assertEquals(SystemCommand.Navigation.CLOSE_ALL_APPS,SystemCommands.parse("close all running applications"))
        assertEquals(SystemCommand.Tap("Search"),SystemCommands.parse("tap on Search"))
        assertTrue(SystemCommands.requiresConfirmation(SystemCommand.Tap("Search")))
    }
    @Test fun strictPlanLimits() {
        assertFalse(VoicePlanPolicy.valid(VoicePlan(emptyList())))
        assertFalse(VoicePlanPolicy.valid(VoicePlan(List(5){VoiceAction.Navigate.HOME})))
        assertTrue(VoicePlanPolicy.valid(VoicePlan(listOf(VoiceAction.Open("WhatsApp"),VoiceAction.Search(null,"Asim")))))
        assertTrue(VoicePlanPolicy.valid(VoicePlan(listOf(VoiceAction.Open("WhatsApp"),VoiceAction.Scroll.DOWN))))
        assertFalse(VoicePlanPolicy.valid(VoicePlan(listOf(VoiceAction.Search("WhatsApp","a".repeat(301))))))
    }
    @Test fun cloudGrounding() {
        val plan=VoicePlan(listOf(VoiceAction.Search("WhatsApp","Asim")))
        assertTrue(VoicePlanPolicy.cloudValid(plan,"Could you see if Asim is on WhatsApp?"))
        assertFalse(VoicePlanPolicy.cloudValid(plan,"Find Ali on WhatsApp"))
        assertFalse(VoicePlanPolicy.cloudValid(plan,"Find Asim in Telegram"))
        assertFalse(VoicePlanPolicy.eligibleForCloud("Search for my API key"))
        assertFalse(VoicePlanPolicy.eligibleForCloud("Unlock my phone"))
        assertFalse(VoicePlanPolicy.eligibleForCloud("Delete my messages"))
    }
    @Test fun namesAndQueriesStayData() {
        assertFalse(VoicePlanPolicy.validName("https://example.com"))
        assertFalse(VoicePlanPolicy.validQuery("Asim\nhello"))
        assertFalse(VoicePlanPolicy.validQuery("Asim and send a message"))
        assertTrue(VoicePlanPolicy.validQuery("Python and JavaScript"))
        assertTrue(VoicePlanPolicy.validQuery("Asim Ali"))
    }
    @Test fun openFacebookThenScroll() {
        val expected=listOf(VoiceAction.Open("Facebook"),VoiceAction.Scroll.DOWN)
        assertEquals(expected,action("Open Facebook and scroll down"))
        assertEquals(expected,action("Open Facebook then scroll down"))
        assertTrue(VoicePlanPolicy.directLocal(VoicePlan(expected)))
        assertEquals(listOf(VoiceAction.Open("Facebook"),VoiceAction.Scroll.UP),action("Open Facebook and swipe up"))
    }
    @Test fun explicitOpenSearch(){
        assertEquals(listOf(VoiceAction.OpenSearch("WhatsApp")),action("Open WhatsApp and tap search"))
        assertEquals(listOf(VoiceAction.OpenSearch("WhatsApp")),action("Tap the search icon in WhatsApp"))
        assertEquals(listOf(VoiceAction.OpenSearch(null)),action("Click on the search box",true))
    }
    @Test fun scopedContextAndConfirmedLabels(){
        assertFalse(VoicePlanPolicy.valid(VoicePlan(listOf(VoiceAction.Navigate.HOME,VoiceAction.Scroll.DOWN))))
        assertFalse(VoicePlanPolicy.valid(VoicePlan(listOf(VoiceAction.Search("Google","coding"),VoiceAction.Scroll.DOWN))))
        assertFalse(VoicePlanPolicy.valid(VoicePlan(listOf(VoiceAction.Navigate.BACK,VoiceAction.Select("Notifications")))))
        assertTrue(VoicePlanPolicy.valid(VoicePlan(listOf(VoiceAction.Open("Facebook"),VoiceAction.Select("Notifications")))))
        assertFalse(VoicePlanPolicy.directLocal(VoicePlan(listOf(VoiceAction.Open("Facebook"),VoiceAction.Select("Notifications")))))
        assertEquals(listOf(VoiceAction.Open("Facebook"),VoiceAction.Select("Notifications")),action("Open Facebook and tap Notifications"))
    }
    @Test fun unsafeSelectLabelsRejected(){
        for(label in listOf("Send","Delete","Post","Sign out","Allow","Payment","Transfer","Buy now","Subscribe","Password","Confirm order")){
            assertFalse(label,VoicePlanPolicy.validControl(label))
        }
        assertTrue(VoicePlanPolicy.validControl("Notifications"))
        assertTrue(VoicePlanPolicy.cloudValid(VoicePlan(listOf(VoiceAction.Select("Notifications"))),"Please activate Notifications"))
        assertFalse(VoicePlanPolicy.cloudValid(VoicePlan(listOf(VoiceAction.Select("Notifications"))),"Please show Home"))
    }
    @Test fun boundedScrollVariations(){
        assertEquals(listOf(VoiceAction.Scroll.UP),action("Scroll up again"))
        assertEquals(listOf(VoiceAction.Scroll.DOWN),action("Move further down"))
        assertEquals(listOf(VoiceAction.Scroll.DOWN,VoiceAction.Scroll.DOWN),action("Scroll down twice"))
        assertNull(action("Keep scrolling forever"))
    }
}
