package com.balochcoder.assistant.domain
import org.junit.Assert.*
import org.junit.Test
class AppTargetPolicyTest {
    private fun c(label:String,pkg:String)=AppTargetPolicy.Candidate(label,pkg)
    @Test fun exactAndSpeechAliases(){
        val list=listOf(c("Facebook","com.facebook.katana"),c("WhatsApp","com.whatsapp"),c("My Learning","com.example.learning"))
        assertEquals("com.facebook.katana",AppTargetPolicy.resolve("Face Book",list))
        assertEquals("com.whatsapp",AppTargetPolicy.resolve("Whats App",list))
        assertEquals("com.whatsapp",AppTargetPolicy.resolve("WhatsApp app",list))
        assertEquals("com.example.learning",AppTargetPolicy.resolve("My Learning app",list))
        assertEquals(DeviceCommand.Open("Whats App"),DeviceCommands.parse("Open Whats App"))
        assertEquals(listOf(VoiceAction.Search("Whats App","Asim")),NaturalVoice.parse("Open Whats App and search for Asim")?.actions)
        assertEquals("com.example.learning",AppTargetPolicy.resolve("my learning",list))
    }
    @Test fun liteAndOfficialPackageFallback(){
        val lite=listOf(c("Lite","com.facebook.lite"))
        assertEquals("com.facebook.lite",AppTargetPolicy.resolve("Facebook",lite))
        assertEquals("com.facebook.lite",AppTargetPolicy.resolve("Facebook Lite",lite))
        val both=lite+c("Facebook","com.facebook.katana")
        assertEquals("com.facebook.katana",AppTargetPolicy.resolve("Facebook",both))
        assertEquals("com.facebook.lite",AppTargetPolicy.resolve("Facebook Lite",both))
    }
    @Test fun noFuzzyOrUninstalledTargets(){
        assertNull(AppTargetPolicy.resolve("Facebook",listOf(c("Facebook Helper","com.example.helper"))))
        assertNull(AppTargetPolicy.resolve("WhatsApp",listOf(c("WhatsApp Business","com.whatsapp.w4b"))))
        assertNull(AppTargetPolicy.resolve("Facebook",emptyList()))
    }
    @Test fun ambiguityAndBusiness(){
        assertNull(AppTargetPolicy.resolve("Notes",listOf(c("Notes","com.one.notes"),c("Notes","com.two.notes"))))
        assertEquals("com.whatsapp.w4b",AppTargetPolicy.resolve("WhatsApp Business",listOf(c("WA Business","com.whatsapp.w4b"),c("WhatsApp","com.whatsapp"))))
    }
}
