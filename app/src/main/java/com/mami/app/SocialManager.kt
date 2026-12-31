package com.mami.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// שלב 1 של מנהל הסושיאל: מנוע תוכן. כל פעולה שולחת למאמי בקשה מוכנה ומנוסחת היטב
// (רעיונות/תסריט/כיתוב/האנשה) ומראה את התשובה בצ'אט. לא דורש שום אישור או API חיצוני.
@Composable
fun SocialManagerScreen(onClose: () -> Unit, onGenerate: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    Column(
        modifier = Modifier.fillMaxSize().background(BgColor).clickable(enabled = false) { }
    ) {
        // סרגל עליון
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { onClose() },
                contentAlignment = Alignment.Center
            ) { Text("→", color = TextColor, fontSize = 22.sp) }
            Spacer(Modifier.width(6.dp))
            Text("מנהל סושיאל", color = TextColor, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "בחרי מה ליצור — מאמי תכתוב לך בעברית, בסגנון שלך.",
                color = SubColor, fontSize = 14.sp
            )
            Spacer(Modifier.height(16.dp))

            ActionCard("💡", "רעיונות לסרטונים", "10 רעיונות עם פוטנציאל להתפוצץ, כולל הוק ופאנץ'") {
                onGenerate(
                    "תני לי 10 רעיונות לסרטוני טיקטוק/רילס קצרים (עד דקה וחצי) עם פוטנציאל ויראלי, שמתאימים לסגנון ההומור שלי בעברית. " +
                    "לכל רעיון כתבי: כותרת מושכת, הוק חזק ל-3 השניות הראשונות, ורעיון לפאנץ' מצחיק בסוף. בעברית מדוברת, ממוספר."
                )
            }
            ActionCard("📝", "תסריט לסרטון \"הדיירים\"", "תסריט מלא ~90 שניות, דיאלוג לכל דמות") {
                onGenerate(
                    "כתבי תסריט מלא לסרטון מצויר בסדרת \"הדיירים\" (בניין הזית 7: מוטי ועד הבית, דודי שלא משלם, שמעון עם הקוטג', יוסי, אבי, סבא נחום), " +
                    "באורך של כ-90 שניות. דיאלוג מדובר לכל דמות, הומור נקי, עם הוראות סצנה קצרות (מקום, תאורה, אפקט סאונד). בעברית מדוברת."
                )
            }
            ActionCard("#️⃣", "כיתוב + האשטגים", "כיתוב קצר וקולע + האשטגים לפוסט") {
                onGenerate(
                    "כתבי לי כיתוב (caption) קצר, מצחיק וקולע לפוסט סושיאל בעברית בסגנון שלי, " +
                    "ואחריו 12-15 האשטגים רלוונטיים (ערבוב עברית ואנגלית) לטיקטוק ואינסטגרם."
                )
            }
            ActionCard("📅", "תוכנית תוכן לשבוע", "7 ימים של רעיונות מוכנים לפרסום") {
                onGenerate(
                    "בני לי תוכנית תוכן לשבוע: לכל יום (ראשון עד שבת) רעיון לסרטון קצר אחד בסגנון ההומור שלי בעברית, " +
                    "עם כותרת, רעיון להוק, וההאשטג המרכזי. הציגי כטבלה פשוטה או רשימה ברורה."
                )
            }

            Spacer(Modifier.height(20.dp))
            Text("האנשה / שכתוב", color = TextColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start))
            Spacer(Modifier.height(4.dp))
            Text("הדביקי טקסט ומאמי תהפוך אותו לטבעי, אנושי ובסגנון שלך.", color = SubColor, fontSize = 13.sp, modifier = Modifier.align(Alignment.Start))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                placeholder = { Text("הדביקי כאן טקסט לשכתוב...", color = SubColor) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextColor,
                    unfocusedTextColor = TextColor,
                    focusedBorderColor = AccentColor,
                    unfocusedBorderColor = SubColor.copy(alpha = 0.4f)
                )
            )
            Spacer(Modifier.height(10.dp))
            val ok = draft.trim().length > 1
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (ok) AccentColor else SurfaceColor)
                    .clickable(enabled = ok) {
                        onGenerate("שכתבי את הטקסט הבא שיישמע טבעי, אנושי ובסגנון שלי — עברית מדוברת, קצר וקולע, בלי שתישמע כמו מחשב:\n\n" + draft.trim())
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("האנש את הטקסט", color = if (ok) OnAccent else SubColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(24.dp))
            // הערת כנות על השלבים הבאים
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SurfaceColor).padding(14.dp)
            ) {
                Text("בקרוב: פרסום אוטומטי", color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "כרגע מאמי יוצרת לך את התוכן. השלב הבא — העלאה אוטומטית לרשתות — יתווסף דרך השרת: " +
                    "טלגרם ויוטיוב ראשונים, ואחריהם אינסטגרם וטיקטוק (דורשים אישור של הפלטפורמות).",
                    color = SubColor, fontSize = 12.sp, lineHeight = 18.sp
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// כרטיס פעולה: אימוג'י, כותרת, תיאור קצר.
@Composable
private fun ActionCard(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceColor)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(AccentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) { Text(emoji, fontSize = 20.sp) }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = SubColor, fontSize = 12.sp, lineHeight = 17.sp)
        }
        Text("‹", color = SubColor, fontSize = 22.sp)
    }
}
