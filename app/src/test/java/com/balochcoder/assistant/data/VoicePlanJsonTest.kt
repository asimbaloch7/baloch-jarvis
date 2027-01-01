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
        assertNull(parse("""{"actions":[{"type":"OPEN","app":"WhatsApp"},{"type":"SEARCH","app":null,"query":"Asim"}]}"""))
    }
    @Test fun rejectsWrongJsonTypesAndOversize(){
        assertNull(parse("""{"actions":[{"type":"SEARCH","app":"WhatsApp","query":11}]}"""))
        assertNull(parse("""{"actions":[]}"""))
        assertNull(parse("""{"actions":[{"type":"HOME"},{"type":"HOME"},{"type":"HOME"},{"type":"HOME"},{"type":"HOME"}]}"""))
        assertNull(parse("x".repeat(12001)))
    }
}
