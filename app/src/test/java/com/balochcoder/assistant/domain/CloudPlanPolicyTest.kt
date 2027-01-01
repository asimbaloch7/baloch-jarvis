package com.balochcoder.assistant.domain
import org.junit.Assert.*
import org.junit.Test

class CloudPlanPolicyTest {
    @Test fun cloudCanSuggestOnlySupportedOpenTargets(){
        assertNull(CloudPlanPolicy.validate(Plan(Tool.OPEN,"Camera")))
        assertNotNull(CloudPlanPolicy.validate(Plan(Tool.OPEN,"Banking app")))
        assertNotNull(CloudPlanPolicy.validate(Plan(Tool.OPEN,"intent://open")))
    }
    @Test fun cloudDoesNotRelaxPlanValidation(){
        assertNotNull(CloudPlanPolicy.validate(Plan(Tool.REMINDER,"Expired",due=1),now=2))
        assertNotNull(CloudPlanPolicy.validate(Plan(Tool.FOLLOW_UP,"Client","")))
        assertNull(CloudPlanPolicy.validate(Plan(Tool.ANSWER,"Hello")))
    }
    @Test fun everyTapAndDictatedTextRequiresConfirmation(){
        assertTrue(SystemCommands.requiresConfirmation(SystemCommand.Tap("Library")))
        assertTrue(SystemCommands.requiresConfirmation(SystemCommand.Dictate("Hello")))
        assertFalse(SystemCommands.requiresConfirmation(SystemCommand.Navigation.BACK))
    }
}
