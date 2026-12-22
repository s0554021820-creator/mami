plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// מפתחות ה-AI נקראים מהסביבה (GitHub Secrets) בזמן בנייה. הערה: כל ערך שמוזרק
// כאן מגיע בסוף לתוך ה-APK וניתן לחילוץ, לכן הדרך הבטוחה היא BYOK - שהמשתמש
// מדביק מפתח משלו בהגדרות מאמי. ברירת מחדל ריקה כדי שלא יזלוג מפתח לכל מי שמחזיק APK.
// אבטחה: ה-workflow הרשמי כבר לא מעביר את המפתחות האלה. משאירים את השדות ריקים
// כברירת מחדל (וגם בנייה מקומית לא תכניס מפתח אם לא הוגדר במכוון).
val groqKey: String = System.getenv("GROQ_API_KEY") ?: ""
val claudeKey: String = System.getenv("CLAUDE_API_KEY") ?: ""
val nvidiaKey: String = System.getenv("NVIDIA_API_KEY") ?: ""

// שרת ה-AI המובנה: הכתובת אינה סוד (רק נקודת קצה), אבל הטוקן כן - לכן הוא מוזרק
// בזמן בנייה מתוך Secret (APP_TOKEN) ולא נכתב בקוד הציבורי. ברירת מחדל ריקה
// לבנייה מקומית ללא Secret. כך ה-APK הרשמי (מ-GitHub Actions) מגיע עם חיבור
// מובנה מוכן, בלי שהמשתמשת צריכה להגדיר כלום, ובלי שהטוקן יזלוג למאגר הציבורי.
val serverUrl: String = System.getenv("MAMI_SERVER_URL") ?: "https://mami-server.s0554021820.workers.dev"
val serverToken: String = System.getenv("MAMI_SERVER_TOKEN") ?: (System.getenv("APP_TOKEN") ?: "")

// מספר בנייה עולה (מ-GitHub Actions). משמש לעדכון אוטומטי: האפליקציה משווה אותו
// למספר הבנייה שב-Release האחרון, וכך יודעת אם יצאה גרסה חדשה. 0 בבנייה מקומית.
val buildNumber: Int = (System.getenv("MAMI_BUILD_NUMBER") ?: System.getenv("GITHUB_RUN_NUMBER") ?: "0").toIntOrNull() ?: 0

android {
    namespace = "com.mami.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mami.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "0.6"
        buildConfigField("String", "GROQ_API_KEY", "\"$groqKey\"")
        buildConfigField("String", "CLAUDE_API_KEY", "\"$claudeKey\"")
        buildConfigField("String", "NVIDIA_API_KEY", "\"$nvidiaKey\"")
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        buildConfigField("String", "SERVER_TOKEN", "\"$serverToken\"")
        buildConfigField("int", "BUILD_NUMBER", "$buildNumber")
    }

    // חתימה: הסיסמאות והמפתח נקראים מהסביבה (GitHub Secrets) ולא כתובים בקוד.
    // ה-keystore עצמו לא נמצא במאגר - הוא מפוענח בזמן בנייה מתוך Secret.
    signingConfigs {
        create("mami") {
            storeFile = rootProject.file(System.getenv("MAMI_KEYSTORE_FILE") ?: "mami.keystore")
            storePassword = System.getenv("MAMI_KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("MAMI_KEY_ALIAS") ?: "mami"
            keyPassword = System.getenv("MAMI_KEY_PASSWORD") ?: ""
        }
    }

    buildTypes {
        getByName("debug") {
            // משתמשים בחתימה המותאמת רק אם הוגדרו סיסמאות בסביבה; אחרת Gradle
            // ישתמש ב-debug key הדיפולטי (לבנייה מקומית/בלי Secrets).
            if (!System.getenv("MAMI_KEYSTORE_PASSWORD").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("mami")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-transformer:1.4.1")
    implementation("androidx.media3:media3-effect:1.4.1")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    implementation("org.jsoup:jsoup:1.17.2")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // מנוע מילת הפעלה אמין ואופליין (Porcupine). מילות הפעלה אנגליות מובנות חינם.
    implementation("ai.picovoice:porcupine-android:3.0.2")
    // מנוע JavaScript להרצת קוד (כלי קוד/אנליזה כמו בקלוד). optimizationLevel=-1 חובה באנדרואיד.
    implementation("org.mozilla:rhino:1.7.14")
    // Shizuku: הרשאת-של (ADB) בלי רוט. מאפשר פעולות-מערכת "מאחורי הקלעים" (כיבוי/הדלקת
    // Wi-Fi/Bluetooth בשקט, התקנה שקטה, מתן הרשאות) כשהמשתמש הפעיל את Shizuku במכשיר.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    // בדיקות יחידה (רצות ב-JVM, בלי מכשיר) - תופסות שבירות בפונקציות הליבה.
    testImplementation("junit:junit:4.13.2")
}
