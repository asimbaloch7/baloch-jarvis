package com.balochcoder.assistant.domain

/** Recognize search semantics, never treat a generic focused editor or chat composer as search. */
object SearchSurfacePolicy {
    private val labels=Regex("(?i)^(?:search(?: (?:chats|messages|conversations|contacts|people|apps|files|mail|emails|videos|posts|here|anything|all))?|find(?: (?:chats|messages|contacts))?|search or type (?:a )?(?:url|web address))\\s*[.…:]*$")
    private val ids=Regex("(?i)^(?:search|query)(?:_(?:bar|box|field|view|input|edit|edit_text|textfield|text_field|src_text|text|query|button|action|icon|entry|container|toolbar))*$|^(?:action_search|menu_search|btn_search|searchview|searchsrc|searchinput|searchedittext|searchbar|searchbox|searchfield)$")
    fun label(s:String?)=s?.trim()?.let{labels.matches(it)}==true
    fun resourceId(s:String?)=s?.substringAfterLast('/')?.let{ids.matches(it)}==true
    fun editor(id:String?,hint:String?,description:String?):Boolean {
        if(listOfNotNull(id,hint,description).any{SystemCommands.protectedLabel(it)})return false
        // A content description alone is not sufficient if it describes a different kind of input.
        return resourceId(id)||label(hint)||label(description)
    }
}
