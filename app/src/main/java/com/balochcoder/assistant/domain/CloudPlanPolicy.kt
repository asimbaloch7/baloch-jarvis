package com.balochcoder.assistant.domain

/** A model may suggest an allowlisted app, never directly invoke phone controls. */
object CloudPlanPolicy {
    private val supported = setOf("settings","wi-fi","bluetooth","display","camera","calculator","calendar","github","baloch coder","browser")
    fun validate(plan:Plan, now:Long=System.currentTimeMillis()):String? =
        PlanPolicy.validate(plan,now) ?: if(plan.tool==Tool.OPEN && plan.title.trim().lowercase(java.util.Locale.ROOT) !in supported)
            "The AI suggested an unsupported app. Use an explicit local open command." else null
}
