package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.appStringsFor
import com.example.data.normalizeLanguageCode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyScreen(
    appLanguage: String,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val strings = remember(appLanguage) { appStringsFor(appLanguage) }
    val langCode = remember(appLanguage) { normalizeLanguageCode(appLanguage) }

    val bannerText = when (langCode) {
        "Hindi" -> "आपकी असली ईमेल और Google नाम 100% छिपे (hidden) रहते हैं — चैट में केवल आपका निकनेम और Custom @Username दिखता है।"
        "English" -> "Your real email and Google account name stay 100% hidden from everyone — only your chosen Nickname and Custom @Username are visible."
        "Bhojpuri" -> "राउर असली ईमेल आ Google नाम 100% छुपल रहेला — चैट में खाली राउर निकनेम आ Custom @Username ही देखाई देला।"
        "Marathi" -> "तुमचा खरा ईमेल आणि Google नाव 100% लपलेले राहते — फक्त तुमचे निकनेम आणि Custom @Username इतरांना दिसते."
        "Gujarati" -> "તમારું અસલી ઇમેઇલ અને Google નામ 100% છુપાયેલું રહે છે — માત્ર તમારું નિકનેમ અને Custom @Username જ દેખાય છે."
        "Punjabi" -> "ਤੁਹਾਡੀ ਅਸਲੀ ਈਮੇਲ ਅਤੇ Google ਨਾਮ 100% ਗੁਪਤ ਰਹਿੰਦੇ ਹਨ — ਸਿਰਫ਼ ਤੁਹਾਡਾ ਨਿਕਨੇਮ ਅਤੇ Custom @Username ਹੀ ਦਿਖਦਾ ਹੈ।"
        "Bengali" -> "আপনার আসল ইমেইল ও Google নাম 100% গোপন থাকে — শুধুমাত্র আপনার নিকনেম এবং Custom @Username অন্যরা দেখতে পায়।"
        "Tamil" -> "உங்கள் உண்மையான மின்னஞ்சல் மற்றும் Google பெயர் 100% மறைக்கப்பட்டுள்ளது — உங்கள் புனைப்பெயர் மற்றும் Custom @Username மட்டுமே தெரியும்."
        else -> "Aapki real email aur Google account ka naam 100% hidden rehta hai — chats me sirf aapka Nickname aur Custom @Username hi dikhta hai."
    }

    val sections = when (langCode) {
        "Hindi" -> listOf(
            "1. 100% प्राइवेसी-फर्स्ट पहचान" to "आपकी Google ईमेल और असली नाम कभी भी पब्लिक प्रोफ़ाइल या अन्य यूज़र्स को नहीं दिखाया जाता। केवल आपका निकनेम, अवतार/डीपी और Custom @Username दिखता है।",
            "2. चैट, वॉइस नोट और AI सुरक्षा" to "GupShup Room, मेरी चैट्स और दिल से सुकून की बातचीत व छोटे वॉइस मैसेज सुरक्षित Firebase Firestore नियमों के तहत स्टोर होते हैं।",
            "3. नियंत्रण और सुरक्षा उपकरण" to "आप हर चैट में Report, Block, Unsend/Delete और Clear Chat का उपयोग कर सकते हैं। अभद्र भाषा फ़िल्टर स्वतः सक्रिय रहता है।",
            "4. अकाउंट और डेटा स्थायी रूप से हटाएं" to "Settings से 'Delete My Account' दबाने पर आपका पब्लिक प्रोफ़ाइल, प्राइवेट जानकारी, @username और Dil Se Sukoon चैट डेटा स्थायी रूप से हट जाता है।"
        )
        "English" -> listOf(
            "1. 100% Hidden Email & Privacy-First Identity" to "Your Google email and real Google name are isolated in private storage and never shown to other users. Only your Nickname, Avatar, and Custom @Username appear.",
            "2. Chat, Voice Notes & AI Data Safety" to "GupShup Room, My Chats, and Dil Se Sukoon messages (including short <=15s voice notes) are protected by strict Firebase Firestore security rules.",
            "3. Moderation & Media Permissions" to "Profile photos use Android's zero-permission Photo Picker. Microphone permission is requested only when recording a voice message.",
            "4. Full Account & Data Deletion" to "You can permanently delete your profile, private info, @username, and Dil Se Sukoon history anytime using 'Delete My Account' in Settings."
        )
        "Bhojpuri" -> listOf(
            "1. 100% प्राइवेसी-फर्स्ट पहचान" to "राउर Google ईमेल आ असली नाम कवनो दोसरा यूज़र के कबो ना देखाई देला। खाली राउर निकनेम, डीपी आ Custom @Username दिखेला।",
            "2. चैट, वॉइस नोट आ AI सुरक्षा" to "GupShup Room, हमर चैट्स आ दिल से सुकून के बात आ वॉइस मैसेज सुरक्षित Firebase नियमों में रहेला।",
            "3. परमिशन आ सुरक्षा टूल" to "प्रोफ़ाइल फ़ोटो खातिर बिना परमिशन वाला Photo Picker आ वॉइस नोट खातिर Mic खाली रिकॉर्डिंग के बेरा मांगल जाला।",
            "4. पूरा अकाउंट डिलीट करे के अधिकार" to "Settings के 'Delete Account' से रउआ आपन प्रोफ़ाइल, @username आ डेटा हमेशा खातिर हटा सकेनी।"
        )
        else -> listOf(
            "1. 100% Hidden Email & Privacy-First Identity" to "Aapki Google email aur real Google naam private collection me surakshit rehte hain aur kisi dusre user ko kabhi nahi dikhte. Chat me sirf aapka Nickname, DP aur Custom @Username dikhta hai.",
            "2. Chat, Voice Notes & AI Suraksha" to "GupShup Room, Meri Chats aur Dil Se Sukoon ke messages aur voice notes strict Firebase Firestore security rules se surakshit rehte hain.",
            "3. Permissions aur Suraksha Tools" to "Profile photo ke liye zero-permission Photo Picker aur Voice note ke liye Mic permission sirf recording ke waqt li jaati hai. Har chat me Report, Block aur Unsend uplabdh hai.",
            "4. Account & Data Delete Karne ka Haq" to "Settings ke 'Delete My Account' option se aap apna public profile, private info, @username aur Dil Se Sukoon chats hamesha ke liye delete kar sakte hain."
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(strings.privacyPolicyTitle, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("privacy_policy_screen_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backLabel
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                sections.forEach { (title, body) ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
