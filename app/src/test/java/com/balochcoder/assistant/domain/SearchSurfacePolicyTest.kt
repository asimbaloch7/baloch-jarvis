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
}
