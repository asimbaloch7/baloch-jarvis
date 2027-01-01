package com.balochcoder.assistant.domain
import org.junit.Assert.*
import org.junit.Test

class DeviceCommandsTest {
    @Test fun openCamera(){assertEquals(DeviceCommand.Open("camera"),DeviceCommands.parse("open camera"))}
    @Test fun googleCompound(){assertEquals(DeviceCommand.Search(DeviceCommand.Engine.GOOGLE,"programming"),DeviceCommands.parse("Open Google and search for programming."))}
    @Test fun youtubeSearch(){assertEquals(DeviceCommand.Search(DeviceCommand.Engine.YOUTUBE,"Kotlin tutorials"),DeviceCommands.parse("search YouTube for Kotlin tutorials"))}
    @Test fun googleSearch(){assertEquals(DeviceCommand.Search(DeviceCommand.Engine.GOOGLE,"Android"),DeviceCommands.parse("search for Android"))}
    @Test fun volumeValid(){assertEquals(DeviceCommand.Volume(DeviceCommand.VolumeMode.SET,50),DeviceCommands.parse("set volume to 50 percent"))}
    @Test fun volumeInvalid(){assertNull(DeviceCommands.parse("set volume to 110 percent"))}
    @Test fun torch(){assertEquals(DeviceCommand.Torch(true),DeviceCommands.parse("turn on the flashlight"));assertEquals(DeviceCommand.Torch(false),DeviceCommands.parse("turn flashlight off"))}
    @Test fun settingsOnly(){assertEquals(DeviceCommand.Settings("wifi"),DeviceCommands.parse("turn on wifi"))}
    @Test fun dialerOnly(){assertEquals(DeviceCommand.Dial("+923001234567"),DeviceCommands.parse("dial +92 300 1234567"))}
    @Test fun rejectUnsafeCompound(){assertNull(DeviceCommands.parse("open settings and erase everything"));assertNull(DeviceCommands.parse("adb shell am start"))}
    @Test fun voiceDecision(){assertEquals(VoicePolicy.Decision.APPROVE,VoicePolicy.decision("Yes please."));assertEquals(VoicePolicy.Decision.CANCEL,VoicePolicy.decision("cancel"));assertEquals(VoicePolicy.Decision.STOP,VoicePolicy.decision("stop listening"));assertEquals(VoicePolicy.Decision.OTHER,VoicePolicy.decision("yesterday I said yes"))}
    @Test fun naturalNoteAndTask(){assertEquals(Tool.TASK,OfflineAgent.plan("create a task Review DSA")?.tool);assertEquals(Tool.PROJECT,OfflineAgent.plan("create a project Agent Lab")?.tool)}
    @Test fun maps(){assertEquals(DeviceCommand.Search(DeviceCommand.Engine.MAPS,"Peshawar"),DeviceCommands.parse("navigate to Peshawar"))}
}
