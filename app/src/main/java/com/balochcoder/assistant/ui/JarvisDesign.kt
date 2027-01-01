package com.balochcoder.assistant.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.balochcoder.assistant.R
import com.balochcoder.assistant.domain.Kind

// Jarvis Orbit • native, high-contrast dark theme with warm task accents.
internal val Paper = Color(0xFF121216)
internal val Panel = Color(0xFF212126)
internal val Elevated = Color(0xFF2A2A31)
internal val Outline = Color(0xFF41414A)
internal val Ink = Color(0xFFFAF8F3)
internal val Muted = Color(0xFFB8B7BF)
internal val Orange = Color(0xFFFFB46F)
internal val Cream = Color(0xFFFFDEB0)
internal val DarkInk = Color(0xFF211B18)
internal val Mint = Color(0xFFA9DDC9)
internal val Lilac = Color(0xFFC6B8FF)
internal val Sky = Color(0xFFA6CFFF)
internal val Coral = Color(0xFFFFAAA1)

internal val Palette = darkColorScheme(
    primary=Orange, onPrimary=DarkInk, primaryContainer=Color(0xFF493020), onPrimaryContainer=Cream,
    secondary=Lilac, onSecondary=Color(0xFF29223B), secondaryContainer=Color(0xFF38304F), onSecondaryContainer=Lilac,
    tertiary=Mint, onTertiary=Color(0xFF1B3029), tertiaryContainer=Color(0xFF233A34), onTertiaryContainer=Mint,
    background=Paper, onBackground=Ink, surface=Panel, onSurface=Ink,
    surfaceVariant=Elevated, onSurfaceVariant=Muted, outline=Outline, outlineVariant=Color(0xFF35353C),
    surfaceContainer=Panel,surfaceContainerHigh=Elevated,surfaceContainerHighest=Color(0xFF34343B),
    error=Coral,onError=Color(0xFF411F1C), errorContainer=Color(0xFF44282A),onErrorContainer=Coral
)
internal val JarvisTypography = Typography(
    headlineLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Bold,fontSize=32.sp,lineHeight=37.sp,letterSpacing=(-.9).sp),
    headlineMedium=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Bold,fontSize=27.sp,lineHeight=33.sp,letterSpacing=(-.5).sp),
    titleLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Bold,fontSize=21.sp,lineHeight=27.sp),
    titleMedium=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.SemiBold,fontSize=17.sp,lineHeight=23.sp),
    titleSmall=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.SemiBold,fontSize=14.sp,lineHeight=20.sp),
    bodyLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=16.sp,lineHeight=24.sp),
    bodyMedium=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=14.sp,lineHeight=21.sp),
    bodySmall=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=12.sp,lineHeight=17.sp),
    labelLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.SemiBold,fontSize=14.sp,lineHeight=20.sp),
    labelMedium=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Medium,fontSize=12.sp,lineHeight=17.sp),
    labelSmall=TextStyle(fontFamily=FontFamily.SansSerif,fontWeight=FontWeight.Medium,fontSize=11.sp,lineHeight=15.sp)
)
internal val JarvisShapes = Shapes(
    extraSmall=RoundedCornerShape(9.dp), small=RoundedCornerShape(13.dp), medium=RoundedCornerShape(18.dp),
    large=RoundedCornerShape(24.dp), extraLarge=RoundedCornerShape(30.dp)
)
internal enum class Tab(val label:String,val icon:Int) {
    TODAY("Today",R.drawable.nav_today), PROJECTS("Projects",R.drawable.nav_projects), AGENT("Agent",R.drawable.nav_agent),
    MEMORY("Memory",R.drawable.nav_memory), MORE("More",R.drawable.nav_more)
}
internal enum class MoreTab(val label:String,val icon:Int,val accent:Color) {
    INBOX("Inbox",R.drawable.ui_bell,Sky), DRAFTS("Drafts",R.drawable.ui_note,Coral),
    ROUTINES("Routines",R.drawable.ui_routine,Orange), DEVELOPER("Developer",R.drawable.ui_code,Lilac),
    SETTINGS("Settings",R.drawable.ui_settings,Mint)
}
internal fun kindAccent(kind:Kind): Color=when(kind){
    Kind.TASK->Orange;Kind.REMINDER->Sky;Kind.PROJECT->Lilac;Kind.MEMORY->Mint;Kind.CONTENT->Cream;Kind.FOLLOW_UP->Coral
}
internal fun kindIcon(kind:Kind):Int=when(kind){
    Kind.TASK->R.drawable.ui_check;Kind.REMINDER->R.drawable.ui_clock;Kind.PROJECT->R.drawable.nav_projects
    Kind.MEMORY->R.drawable.nav_memory;Kind.CONTENT->R.drawable.ui_note;Kind.FOLLOW_UP->R.drawable.ui_bell
}
@Composable internal fun Glyph(id:Int, description:String?=null, tint:Color=Ink, size:Dp=22.dp) =
    Icon(painterResource(id), contentDescription=description, tint=tint,modifier=Modifier.size(size))

@Composable internal fun OrbitMark(size:Dp=40.dp,light:Boolean=false){
    Box(Modifier.size(size).clip(RoundedCornerShape(size*.30f)).background(if(light)DarkInk else Color(0xFF382C24)),
        contentAlignment=Alignment.Center){
        Glyph(R.drawable.ic_orbit,tint=if(light)Cream else Orange,size=size*.72f)
    }
}
@Composable internal fun IconTile(id:Int,accent:Color,size:Dp=42.dp){
    Box(Modifier.size(size).clip(RoundedCornerShape(size*.32f)).background(accent.copy(alpha=.13f)),contentAlignment=Alignment.Center){
        Glyph(id,tint=accent,size=size*.53f)
    }
}
@Composable internal fun StatusPill(text:String,accent:Color=Mint){
    Row(Modifier.clip(CircleShape).background(accent.copy(alpha=.11f)).padding(horizontal=10.dp,vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Box(Modifier.size(6.dp).clip(CircleShape).background(accent))
        Text(text,color=accent,style=MaterialTheme.typography.labelSmall,maxLines=1)
    }
}
@Composable internal fun AppHeader(hybrid:Boolean,onSettings:()->Unit){
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start=18.dp,end=12.dp,top=5.dp,bottom=5.dp).heightIn(min=48.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        OrbitMark(39.dp)
        Text("Jarvis",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
        StatusPill(if(hybrid)"Hybrid mode" else "Local mode", if(hybrid)Mint else Lilac)
        IconButton(onClick=onSettings,modifier=Modifier.size(48.dp)){Glyph(R.drawable.ui_settings,"Settings",Muted,23.dp)}
    }
}
@Composable internal fun OrbitDock(selected:Tab,onSelect:(Tab)->Unit){
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start=12.dp,end=12.dp,top=4.dp,bottom=8.dp)){
        Surface(shape=RoundedCornerShape(24.dp),color=Panel,border=BorderStroke(1.dp,Outline),shadowElevation=6.dp,
            modifier=Modifier.fillMaxWidth()){
            Row(Modifier.padding(horizontal=5.dp,vertical=5.dp).selectableGroup(),verticalAlignment=Alignment.CenterVertically){
                Tab.entries.forEach{tab->
                    val active=selected==tab
                    val center=tab==Tab.AGENT
                    val tint=if(active)Orange else Muted
                    Column(Modifier.weight(1f).heightIn(min=65.dp).clip(RoundedCornerShape(17.dp))
                        .background(if(active&&!center)Color(0xFF3B2C24) else Color.Transparent)
                        .selectable(selected=active,role=Role.Tab,onClick={onSelect(tab)})
                        .padding(horizontal=2.dp,vertical=4.dp),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp,Alignment.CenterVertically)){
                        if(center){
                            Box(Modifier.size(35.dp).clip(CircleShape).background(if(active)Orange else Color(0xFF40354D)),
                                contentAlignment=Alignment.Center){Glyph(R.drawable.ic_orbit,tint=if(active)DarkInk else Lilac,size=25.dp)}
                        }else Glyph(tab.icon,tint=tint,size=23.dp)
                        Text(tab.label,color=if(active)Orange else Muted,style=MaterialTheme.typography.labelSmall,
                            maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=if(active)FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}
@Composable internal fun ToolRail(selected:MoreTab,onSelect:(MoreTab)->Unit){
    Row(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,top=8.dp,bottom=4.dp)
        .horizontalScroll(androidx.compose.foundation.rememberScrollState()).selectableGroup(),
        horizontalArrangement=Arrangement.spacedBy(8.dp)){
        MoreTab.entries.forEach{tab->
            val active=selected==tab
            Row(Modifier.clip(RoundedCornerShape(15.dp)).background(if(active)tab.accent else Panel)
                .selectable(selected=active,role=Role.Tab,onClick={onSelect(tab)})
                .heightIn(min=48.dp).padding(horizontal=13.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(7.dp)){
                Glyph(tab.icon,tint=if(active)DarkInk else tab.accent,size=19.dp)
                Text(tab.label,color=if(active)DarkInk else Ink,style=MaterialTheme.typography.labelLarge)
            }
        }
    }
}
