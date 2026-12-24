package com.mami.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

// עיגול-מוקד גדול ורך סביב אייקון קו, כדי שלכל עמוד יהיה דימוי מרכזי ברור.
@Composable
private fun FeatureCircle(icon: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(132.dp)
            .clip(CircleShape)
            .background(AccentColor.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.scale(2.4f)) { icon() }
    }
}

// עמוד בודד באונבורדינג: דימוי מרכזי גדול, כותרת וגוף ממורכזים.
@Composable
private fun OnboardPage(title: String, body: String, focus: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        focus()
        Spacer(Modifier.height(44.dp))
        Text(title, color = TextColor, fontSize = 27.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, lineHeight = 35.sp)
        Spacer(Modifier.height(14.dp))
        Text(body, color = SubColor, fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 25.sp)
    }
}

// חץ "קדימה" נקי. ב-RTL ההתקדמות היא שמאלה, אז החץ מצביע שמאלה.
@Composable
private fun NextChevron(color: Color) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val w = size.width; val h = size.height
        val sw = 2.6.dp.toPx()
        drawLine(color, Offset(w * 0.62f, h * 0.24f), Offset(w * 0.36f, h * 0.5f), sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.36f, h * 0.5f), Offset(w * 0.62f, h * 0.76f), sw, cap = StrokeCap.Round)
    }
}

// אונבורדינג רב-עמודי: דימוי מרכזי לכל רעיון, מעבר חלק (דהייה+סקייל),
// נקודות-גלולה, וכפתור קדימה עגול. בעמוד האחרון הכפתור ממשיך הלאה (onDone).
@Composable
fun OnboardingFlow(onDone: () -> Unit) {
    val pages = 4
    val pager = rememberPagerState(pageCount = { pages })
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == pages - 1
    Column(
        modifier = Modifier.fillMaxSize().background(BgColor).clickable(enabled = false) { }
    ) {
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            // מרחק העמוד מהמרכז -> דהייה והקטנה עדינה, לתחושה חלקה בהחלקה.
            val off = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
            Box(
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = 1f - off * 0.55f
                    val s = 1f - off * 0.08f
                    scaleX = s; scaleY = s
                },
                contentAlignment = Alignment.Center
            ) {
                when (page) {
                    0 -> OnboardPage("ברוכים הבאים למאמי", "העוזרת החכמה שלך לאנדרואיד — בעברית מלאה, בלי מאמץ.") { MamiOrb(118.dp, 0) }
                    1 -> OnboardPage("שאלי אותי כל דבר", "ידע, עצות, תרגום, חישובים וניסוחים — כמו עוזר AI מלא, מתי שבא לך.") { FeatureCircle { ChatIcon(AccentColor) } }
                    2 -> OnboardPage("ואני גם עושה דברים בטלפון", "הודעות, פתיחת אפליקציות, תזכורות והתראות — בפקודה אחת, בלי לחפש.") { FeatureCircle { PhoneLineIcon(AccentColor) } }
                    else -> OnboardPage("הפרטיות שלך קודמת", "הכול מוצפן, ושום דבר לא קורה בלי האישור שלך. תמיד את בשליטה.") { FeatureCircle { LockIcon(AccentColor) } }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // דילוג (מופיע כל עוד לא בעמוד האחרון)
            Box(modifier = Modifier.width(56.dp), contentAlignment = Alignment.CenterStart) {
                if (!last) Text("דילוג", color = SubColor, fontSize = 15.sp, modifier = Modifier.clickable { onDone() })
            }
            Spacer(Modifier.weight(1f))
            // נקודות-גלולה: הפעילה מתרחבת
            Row(verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until pages) {
                    val on = i == pager.currentPage
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(7.dp)
                            .width(if (on) 22.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (on) AccentColor else SubColor.copy(alpha = 0.35f))
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            // כפתור קדימה / המשך
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(AccentColor)
                    .clickable {
                        if (!last) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                        else onDone()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (last) Text("✓", color = OnAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                else NextChevron(OnAccent)
            }
        }
    }
}

// שער התחברות חובה: גוגל כאפשרות ראשית, אימייל כגיבוי (כדי שאי-אפשר יהיה להינעל
// בחוץ אם הגדרת גוגל עדיין לא הושלמה). חוסם את הכניסה עד שמתחברים.
@Composable
fun LoginGate(onGoogle: () -> Unit, onEmailContinue: (String) -> Unit) {
    var email by remember { mutableStateOf("") }
    var showEmail by remember { mutableStateOf(false) }
    val emailOk = android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    Column(
        modifier = Modifier.fillMaxSize().background(BgColor).clickable(enabled = false) { }.padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        MamiOrb(84.dp, 0)
        Spacer(Modifier.height(24.dp))
        Text("התחברות למאמי", color = TextColor, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        Text("כדי להתחיל, התחברי עם חשבון Google. זה שומר את ההעדפות שלך ומסנכרן בין מכשירים.", color = SubColor, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 23.sp)
        Spacer(Modifier.height(32.dp))
        // כפתור Google ראשי
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White)
                .clickable { onGoogle() }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text("G", color = Color(0xFF4285F4), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            Text("המשך עם Google", color = Color(0xFF1F1F1F), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(16.dp))
        if (!showEmail) {
            Text("או התחברות עם אימייל", color = SubColor, fontSize = 14.sp, modifier = Modifier.clickable { showEmail = true }.padding(8.dp))
        } else {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("האימייל שלך", color = SubColor) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextColor,
                    unfocusedTextColor = TextColor,
                    focusedBorderColor = AccentColor,
                    unfocusedBorderColor = SubColor.copy(alpha = 0.4f)
                )
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (emailOk) AccentColor else SurfaceColor)
                    .clickable(enabled = emailOk) { onEmailContinue(email.trim()) }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("המשך עם אימייל", color = if (emailOk) OnAccent else SubColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("בהמשך את מאשרת את תנאי השימוש ומדיניות הפרטיות של מאמי.", color = SubColor.copy(alpha = 0.7f), fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}
