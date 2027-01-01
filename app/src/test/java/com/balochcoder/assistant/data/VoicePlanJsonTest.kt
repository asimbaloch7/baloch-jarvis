package com.balochcoder.assistant.data

import com.balochcoder.assistant.domain.*
import org.junit.Assert.*
import org.junit.Test

class VoicePlanJsonTest {
    private val utterance="Please find Asim on WhatsApp"
    private fun parse(raw:String)=VoicePlanJson.decode(raw,utterance)
    @Test fun acceptsLiteralBoundedSearch(){
        assertEquals(VoicePlan(listOf(VoiceAction.Search("WhatsApp","Asim"))),parse("""{"actions":[{"type":"SEARCH","app":"WhatsApp","query":"Asim"}]}"""))
    }
    @Test fun rejectsUnknownToolsAndExtras(){
        assertNull(parse("""{"actions":[{"type":"SHELL","command":"adb shell"}]}"""))
        assertNull(parse("""{"actions":[{"type":"SEARCH","app":"WhatsApp","query":"Asim","send":true}]}"""))
        assertNull(parse("""{"actions":[{"type":"TAP","label":"Send"}]}"""))
        assertNull(parse("""{"actions":[{"type":"HOME"}],"execute":true}"""))
    }
    @Test fun rejectsInventionsAndScopeChanges(){
        assertNull(parse("""{"actions":[{"type":"SEARCH","app":"WhatsApp","query":"Ali"}]}"""))
        assertNotNull(parse("""{"actions":[{"type":"OPEN","app":"WhatsApp"},{"type":"SEARCH","app":null,"query":"Asim"}]}"""))
        assertNull(parse("""{"actions":[{"type":"HOME"},{"type":"SEARCH","app":null,"query":"Asim"}]}"""))
    }
    @Test fun rejectsWrongJsonTypesAndOversize(){
        assertNull(parse("""{"actions":[{"type":"SEARCH","app":"WhatsApp","query":11}]}"""))
        assertNull(parse("""{"actions":[]}"""))
        assertNull(parse("""{"actions":[{"type":"HOME"},{"type":"HOME"},{"type":"HOME"},{"type":"HOME"},{"type":"HOME"}]}"""))
        assertNull(parse("x".repeat(12001)))
    }
    @Test fun verifiedAppScrollAndSearch(){
        assertNotNull(VoicePlanJson.decode("""{"actions":[{"type":"OPEN","app":"Facebook"},{"type":"DOWN"}]}""","Open Facebook and scroll down"))
        assertNotNull(VoicePlanJson.decode("""{"actions":[{"type":"OPEN_SEARCH","app":"WhatsApp"},{"type":"SEARCH","app":null,"query":"Asim"}]}""","Open search in WhatsApp and find Asim"))
        assertNull(VoicePlanJson.decode("""{"actions":[{"type":"HOME"},{"type":"DOWN"}]}""","Go home then scroll down"))
    }
    @Test fun literalControlLabelsOnly(){
        assertNotNull(VoicePlanJson.decode("""{"actions":[{"type":"OPEN","app":"Facebook"},{"type":"SELECT","label":"Notifications"}]}""","Open Facebook and tap Notifications"))
        assertNull(VoicePlanJson.decode("""{"actions":[{"type":"SELECT","label":"Settings"}]}""","Tap Notifications"))
        assertNull(VoicePlanJson.decode("""{"actions":[{"type":"SELECT","label":"Send"}]}""","Tap Send"))
        assertNull(VoicePlanJson.decode("""{"actions":[{"type":"SELECT","label":"Notifications","x":4}]}""","Tap Notifications"))
    }
}
