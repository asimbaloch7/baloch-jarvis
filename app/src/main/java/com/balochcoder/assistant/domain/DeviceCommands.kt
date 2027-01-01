package com.balochcoder.assistant.domain

/** Only explicit, user-authored commands match. No model output, shell, automation of third-party UIs. */
sealed interface DeviceCommand {
    data class Open(val app: String) : DeviceCommand
    data class Search(val engine: Engine, val query: String) : DeviceCommand
    data class Volume(val mode: VolumeMode, val percent: Int? = null) : DeviceCommand
    data class Torch(val enabled: Boolean) : DeviceCommand
    data class Dial(val number: String) : DeviceCommand
    data class Settings(val section: String) : DeviceCommand
    enum class Engine { GOOGLE, YOUTUBE, MAPS }
    enum class VolumeMode { SET, UP, DOWN, MUTE, UNMUTE }
}
object DeviceCommands {
    fun parse(raw: String): DeviceCommand? {
        val text=raw.trim().replace(Regex("\\s+")," ").removeSuffix(".").removeSuffix("?")
            .replace(Regex("(?i)^(?:please |hey baloch(?: assistant)?[, ]+|can you |could you )+"), "")
            .trim().removeSuffix(" please")
        val t=text.lowercase(java.util.Locale.ROOT)
        if(t.length>1000) return null
        val combined=Regex("(?i)^(?:open|launch) (google|browser|chrome|youtube|maps|google maps) and search(?: for)? (.+)$").matchEntire(text)
        if(combined!=null) return search(combined.groupValues[1],combined.groupValues[2])
        val search=Regex("(?i)^(?:search(?: on)? (google|youtube|maps|google maps)(?: for)? |(?:search(?: for)?|google) )(.+)$").matchEntire(text)
        if(search!=null) return search(search.groupValues[1],search.groupValues[2])
        val maps=Regex("(?i)^(?:find|navigate to|directions to) (.+?)(?: on (?:google )?maps)?$").matchEntire(text)
        if(maps!=null && (t.startsWith("navigate to ") || t.startsWith("directions to ") || t.endsWith(" maps")))return search("maps",maps.groupValues[1])
        val setting=Regex("(?i)^(?:turn (?:on|off)|enable|disable|toggle) (wi-?fi|bluetooth|mobile data|airplane mode|location|gps|do not disturb)$").matchEntire(text)
        if(setting!=null)return DeviceCommand.Settings(setting.groupValues[1])
        val torch=Regex("(?i)^(?:turn (?:the )?(flashlight|torch) (on|off)|turn (on|off) (?:the )?(flashlight|torch)|(?:switch|set) (?:the )?(flashlight|torch) (on|off))$").matchEntire(text)
        if(torch!=null)return DeviceCommand.Torch(listOf(torch.groupValues[2],torch.groupValues[3],torch.groupValues[6]).any{it.equals("on",true)})
        val level=Regex("(?i)^(?:set (?:media )?volume(?: to)?|volume) (\\d{1,3})\\s*(?:%|percent)?$").matchEntire(text)
        if(level!=null) return level.groupValues[1].toIntOrNull()?.takeIf{it in 0..100}?.let{DeviceCommand.Volume(DeviceCommand.VolumeMode.SET,it)}
        when(t){
            "increase volume","volume up","turn up volume","turn up the volume" -> return DeviceCommand.Volume(DeviceCommand.VolumeMode.UP)
            "decrease volume","volume down","turn down volume","turn down the volume" -> return DeviceCommand.Volume(DeviceCommand.VolumeMode.DOWN)
            "mute","mute volume","mute media" -> return DeviceCommand.Volume(DeviceCommand.VolumeMode.MUTE)
            "unmute","unmute volume","unmute media" -> return DeviceCommand.Volume(DeviceCommand.VolumeMode.UNMUTE)
        }
        val dial=Regex("(?i)^(?:dial|call) (\\+?[0-9][0-9 ()-]{3,24}[0-9])$").matchEntire(text)
        if(dial!=null)return DeviceCommand.Dial(dial.groupValues[1].filter{it.isDigit()||it=='+'})
        val open=Regex("(?i)^(?:open|launch|start) (?:the )?(.+)$").matchEntire(text)
        return open?.groupValues?.get(1)?.let(AppTargetPolicy::cleanName)?.takeIf{it.length in 1..100 && !it.contains(Regex("(?i)\\band\\b|[;\\n]"))}?.let{DeviceCommand.Open(it)}
    }
    private fun search(engine:String, query:String):DeviceCommand.Search? {
        val target=when(engine.lowercase()){ "youtube"->DeviceCommand.Engine.YOUTUBE;"maps","google maps"->DeviceCommand.Engine.MAPS;else->DeviceCommand.Engine.GOOGLE }
        return query.trim().takeIf{it.isNotBlank() && it.length<=500}?.let{DeviceCommand.Search(target,it)}
    }
}
