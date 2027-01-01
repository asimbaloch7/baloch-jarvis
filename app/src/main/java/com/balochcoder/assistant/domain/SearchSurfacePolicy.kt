package com.balochcoder.assistant.domain

/** Narrow semantic selectors for real search controls; exclude composers, results and AI-send controls. */
object SearchSurfacePolicy {
    private val labels=Regex("(?i)^(?:search(?: (?:chat|chats|message|messages|conversations|contact|contacts|people|apps|files|mail|emails|videos|posts|here|anything|all|whatsapp|facebook|instagram|telegram|button|icon))?|find(?: (?:chats|messages|contacts))?|search (?:in|on) (?:whatsapp|facebook|instagram|telegram)|search or type (?:a )?(?:url|web address)|ask meta ai or search|search or ask meta ai|search or ask a question)\\s*[.…:]*$")
    private val ids=Regex("(?i)^(?:(?:menuitem|menu|action|btn|toolbar|top_bar|chat_list|global|main|home|header)_)?(?:search|query)(?:_(?:bar|box|field|view|input|edit|edittext|edit_text|textfield|text_field|src_text|text|query|button|action|icon|entry|container|toolbar|menu|hint|layout|editview))*$|^(?:searchview|searchsrc|searchinput|searchedittext|searchbar|searchbox|searchfield|searchbutton)$")
    fun label(s:String?)=s?.trim()?.replace(Regex("\\s+")," ")?.let{labels.matches(it)}==true
    fun resourceId(s:String?)=s?.substringAfterLast('/')?.let{ids.matches(it)}==true
    fun combinedSearchLabel(s:String?)=s?.trim()?.let{it.equals("Ask Meta AI or search",true)||it.equals("Search or ask Meta AI",true)||it.equals("Search or ask a question",true)}==true
    fun searchContainer(id:String?,className:String?,description:String?)=resourceId(id)||className?.let{it.endsWith("SearchView",true)}==true||label(description)
    fun toolbarContainer(id:String?,className:String?)=id?.substringAfterLast('/')?.lowercase() in setOf("toolbar","action_bar","top_bar","search_toolbar","main_toolbar","header_toolbar")||className?.let{it.endsWith("Toolbar",true)||it.endsWith("ActionBar",true)}==true
    private val composer=Regex("(?i)^(?:entry|composer|compose|message_input|message_edit_text|conversation_entry|chat_input|input_message|reply_input|type a message|write a message|message|reply|write a comment|comment)(?:[. …:]*)$")
    fun editor(id:String?,hint:String?,description:String?,showingHint:String?=null,inSearchContainer:Boolean=false):Boolean {
        if(listOfNotNull(id,hint,description,showingHint).any{SystemCommands.protectedLabel(it)||composer.matches(it.substringAfterLast('/').trim())})return false
        // A generic edit field is never sufficient. A displayed hint may be supplied only if Android marks it as hint text.
        return resourceId(id)||label(hint)||label(description)||label(showingHint)||inSearchContainer
    }
    /** Visible text alone, e.g. a chat named Search, is not a sufficient selector outside a toolbar. */
    fun affordance(id:String?,text:String?,description:String?,toolbar:Boolean):Boolean {
        if(listOfNotNull(id,text,description).any{SystemCommands.protectedLabel(it)})return false
        if(resourceId(id)||label(description))return true
        return label(text)&&(toolbar||combinedSearchLabel(text))
    }
}
