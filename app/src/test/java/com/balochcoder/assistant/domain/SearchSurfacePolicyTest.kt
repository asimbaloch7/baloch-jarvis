package com.balochcoder.assistant.domain

import org.junit.Assert.*
import org.junit.Test

class SearchSurfacePolicyTest {
    @Test fun realSearchHintsAndIds(){
        assertTrue(SearchSurfacePolicy.editor("com.whatsapp:id/search_input",null,null))
        assertTrue(SearchSurfacePolicy.editor("com.whatsapp:id/search_src_text",null,null))
        assertTrue(SearchSurfacePolicy.editor(null,"Search…",null))
        assertTrue(SearchSurfacePolicy.editor(null,"Search chats",null))
    }
    @Test fun ignoresGenericAndSensitiveEditors(){
        assertFalse(SearchSurfacePolicy.editor("com.whatsapp:id/entry","Message",null))
        assertFalse(SearchSurfacePolicy.editor("com.whatsapp:id/text","Type a message",null))
        assertFalse(SearchSurfacePolicy.editor("com.whatsapp:id/search_input","Password",null))
        assertFalse(SearchSurfacePolicy.editor(null,"Search result: Asim",null))
        assertFalse(SearchSurfacePolicy.editor(null,null,null))
    }
    @Test fun noPartialNameMatches(){
        assertFalse(SearchSurfacePolicy.label("Search with Asim"))
        assertFalse(SearchSurfacePolicy.label("Search result"))
        assertFalse(SearchSurfacePolicy.resourceId("com.whatsapp:id/message_search_result"))
        assertFalse(SearchSurfacePolicy.resourceId("com.whatsapp:id/search_result"))
        assertTrue(SearchSurfacePolicy.label("Search"))
    }
    @Test fun modernWhatsAppSearchPillAndToolbarIds(){
        assertTrue(SearchSurfacePolicy.label("Ask Meta AI or search"))
        assertTrue(SearchSurfacePolicy.label("Search or ask Meta AI"))
        assertTrue(SearchSurfacePolicy.resourceId("com.whatsapp:id/menuitem_search"))
        assertTrue(SearchSurfacePolicy.resourceId("com.whatsapp:id/search_edittext"))
        assertTrue(SearchSurfacePolicy.resourceId("com.whatsapp:id/search_bar_container"))
        assertTrue(SearchSurfacePolicy.affordance("com.whatsapp:id/menuitem_search",null,null,true))
        assertTrue(SearchSurfacePolicy.affordance(null,"Ask Meta AI or search",null,false))
        assertTrue(SearchSurfacePolicy.affordance(null,null,"Search",true))
        assertTrue(SearchSurfacePolicy.editor(null,null,null,"Search"))
    }
    @Test fun noChatResultHistoryOrAiSend(){
        assertFalse(SearchSurfacePolicy.affordance(null,"Search",null,false))
        assertFalse(SearchSurfacePolicy.affordance("com.whatsapp:id/search_result","Asim",null,true))
        assertFalse(SearchSurfacePolicy.affordance("com.whatsapp:id/search_clear","Clear",null,true))
        assertFalse(SearchSurfacePolicy.affordance("com.whatsapp:id/send","Send",null,true))
        assertFalse(SearchSurfacePolicy.editor("com.whatsapp:id/entry",null,null,null))
        assertFalse(SearchSurfacePolicy.editor("com.whatsapp:id/search_result",null,null,null))
    }
    @Test fun inheritedSearchContainerNotGenericComposer(){
        assertTrue(SearchSurfacePolicy.searchContainer("com.whatsapp:id/search_bar_container",null,null))
        assertTrue(SearchSurfacePolicy.searchContainer(null,"android.widget.SearchView",null))
        assertTrue(SearchSurfacePolicy.toolbarContainer("com.whatsapp:id/toolbar",null))
        assertTrue(SearchSurfacePolicy.editor("com.whatsapp:id/edit",null,null,null,true))
        assertFalse(SearchSurfacePolicy.editor("com.whatsapp:id/entry","Type a message",null,null,true))
        assertFalse(SearchSurfacePolicy.editor("com.whatsapp:id/entry",null,null,null,true))
        assertFalse(SearchSurfacePolicy.editor(null,"Password",null,null,true))
        assertFalse(SearchSurfacePolicy.editor("com.whatsapp:id/edit",null,null,null,false))
    }
}
