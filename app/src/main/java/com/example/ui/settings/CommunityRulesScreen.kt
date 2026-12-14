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
import androidx.compose.material.icons.filled.Shield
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
fun CommunityRulesScreen(
    appLanguage: String,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val strings = remember(appLanguage) { appStringsFor(appLanguage) }
    val langCode = remember(appLanguage) { normalizeLanguageCode(appLanguage) }

    val introText = when (langCode) {
        "Hindi" -> "मेरा सुकून एक सुरक्षित, शांत और अपनापन भरा परिवार है। कृपया सभी के साथ प्यार, मर्यादा और सम्मान से बात करें।"
        "English" -> "Mera Sukoon is a warm, safe, and respectful community. Please treat everyone here with kindness, dignity, and care."
        "Bhojpuri" -> "मेरा सुकून एगो सुरक्षित, शांत आ अपनापन भरल परिवार ह। कृपया सभे से प्यार, मर्यादा आ सम्मान से बतियाईं।"
        "Marathi" -> "मेरा सुकून हे एक सुरक्षित, शांत आणि आपुलकीचे कुटुंब आहे. कृपया सर्वांशी प्रेम, मर्यादा आणि आदराने बोला."
        "Gujarati" -> "મેરા સુકૂન એક સુરક્ષિત, શાંત અને પ્રેમાળ પરિવાર છે. કૃપા કરીને સૌ સાથે પ્રેમ, મર્યાદા અને આદરથી વાત કરો."
        "Punjabi" -> "ਮੇਰਾ ਸਕੂਨ ਇੱਕ ਸੁਰੱਖਿਅਤ, ਸ਼ਾਂਤ ਅਤੇ ਪਿਆਰ ਭਰਿਆ ਪਰਿਵਾਰ ਹੈ। ਕਿਰਪਾ ਕਰਕੇ ਸਾਰਿਆਂ ਨਾਲ ਪਿਆਰ, ਮਰਿਆਦਾ ਅਤੇ ਸਤਿਕਾਰ ਨਾਲ ਗੱਲ ਕਰੋ।"
        "Bengali" -> "মেরা সুকুন একটি নিরাপদ, শান্ত এবং আপনজনের পরিবার। অনুগ্রহ করে সবার সাথে ভালোবাসা, ভদ্রতা এবং সম্মানের সাথে কথা বলুন।"
        "Tamil" -> "மேரா சுகூன் ஒரு பாதுகாப்பான, அமைதியான மற்றும் அன்பான குடும்பம். அனைவரிடமும் அன்பு, பண்பு மற்றும் மரியாதையுடன் பேசுங்கள்."
        else -> "Mera Sukoon ek surakshit, shant aur apnapan bhara parivaar hai. Kripya sabhi ke saath pyaar, maryada aur samman se baatcheet karein."
    }

    val rules = when (langCode) {
        "Hindi" -> listOf(
            "1. प्यार और शिष्ट भाषा का प्रयोग करें" to "GupShup Room या किसी भी चैट में गाली-गलौच, अभद्र शब्द, बदतमीज़ी या किसी का दिल दुखाने वाली बातें सख्त मना हैं।",
            "2. पर्सनल नंबर व निजी जानकारी सुरक्षित रखें" to "अपना या किसी और का फ़ोन नंबर, WhatsApp, ईमेल, पता या बैंक/UPI विवरण पब्लिक चैट या अनजान लोगों से साझा न करें।",
            "3. सहमति और सम्मान (Follow Request)" to "पर्सनल चैट केवल Follow / Chat Request स्वीकार होने के बाद ही की जा सकती है। किसी पर दबाव न डालें।",
            "4. स्पैम, प्रचार और सुरक्षा" to "अनचाहे लिंक, फ़ेक प्रोफ़ाइल या स्पैम न भेजें। किसी भी समस्या पर चैट के 3-डॉट मेनू से तुरंत Report या Block का उपयोग करें।"
        )
        "English" -> listOf(
            "1. Speak with Kindness & Respect" to "Abusive language, insults, harassment, or disrespectful messages are strictly prohibited across GupShup Room and personal chats.",
            "2. Keep Personal Details Private" to "Never share your or anyone else's phone number, WhatsApp, home address, email, or bank/UPI details in public chats or with strangers.",
            "3. Respect Consent & Chat Requests" to "Personal chats only open after a Follow / Chat Request is accepted. Always respect personal boundaries.",
            "4. Zero Spam & Safe Moderation" to "No spam, impersonation, or unsolicited links. Use Report or Block anytime from the 3-dot menu if someone makes you uncomfortable."
        )
        "Bhojpuri" -> listOf(
            "1. प्यार आ बढ़िया भाषा के इस्तेमाल करीं" to "GupShup Room चाहे कवनो चैट में गारी-गलौज, खराब शब्द या केहू के दिल दुखावे वाला बात सख्त मना बा।",
            "2. पर्सनल नंबर आ निजी जानकारी बचा के राखीं" to "आपन चाहे दोसरा के फोन नंबर, WhatsApp, ईमेल, घर के पता या बैंक/UPI जानकारी पब्लिक चैट में मत शेयर करीं।",
            "3. इजाज़त आ सम्मान (Follow Request)" to "पर्सनल चैट खाली Follow / Chat Request मंज़ूर भइला के बाद ही शुरू होखेला। केहू के परेशान मत करीं।",
            "4. स्पैम मना बा — Report आ Block करीं" to "फ़ेक लिंक या स्पैम मत भेजीं। केहू गलत बात करे त चैट के 3-डॉट मेनू से तुरंत Report चाहे Block करीं।"
        )
        "Marathi" -> listOf(
            "1. प्रेम आणि शिस्तबद्ध भाषा वापरा" to "GupShup Room किंवा कोणत्याही चॅटमध्ये शिवीगाळ, असभ्य शब्द किंवा कोणाचे मन दुखावणारे बोलणे सक्त मनाई आहे.",
            "2. वैयक्तिक नंबर व माहिती गोपनीय ठेवा" to "तुमचा किंवा इतरांचा फोन नंबर, WhatsApp, ईमेल, पत्ता किंवा बँक/UPI माहिती पब्लिक चॅटमध्ये शेअर करू नका.",
            "3. संमती आणि आदर (Follow Request)" to "पर्सनल चॅट फक्त Follow / Chat Request स्वीकारल्यानंतरच सुरू होते. कोणालाही त्रास देऊ नका.",
            "4. स्पॅम टाळा आणि Report / Block वापरा" to "खोटे लिंक्स किंवा स्पॅम पाठवू नका. त्रास वाटल्यास चॅटच्या 3-डॉट मेनूमधून लगेच Report किंवा Block करा."
        )
        "Gujarati" -> listOf(
            "1. પ્રેમ અને સભ્ય ભાષાનો ઉપયોગ કરો" to "GupShup Room કે કોઈપણ ચેટમાં ગાળો, અસભ્ય શબ્દો કે કોઈનું દિલ દુભાય તેવી વાતો સખત મનાઈ છે.",
            "2. પર્સનલ નંબર અને માહિતી ખાનગી રાખો" to "તમારો કે અન્યનો ફોન નંબર, WhatsApp, ઇમેઇલ, સરનામું કે બેંક/UPI વિગતો પબ્લિક ચેટમાં શેર ન કરો.",
            "3. સંમતિ અને આદર (Follow Request)" to "પર્સનલ ચેટ માત્ર Follow / Chat Request સ્વીકાર્યા પછી જ ખુલે છે. કોઈને દબાણ ન કરો.",
            "4. સ્પામ નહીં — Report & Block વાપરો" to "અણગમતી લિંક કે સ્પામ ન મોકલો. કોઈ સમસ્યા હોય તો ચેટના 3-ડોટ મેનૂમાંથી તરત Report અથવા Block કરો."
        )
        "Punjabi" -> listOf(
            "1. ਪਿਆਰ ਅਤੇ ਸਤਿਕਾਰ ਵਾਲੀ ਭਾਸ਼ਾ ਵਰਤੋ" to "GupShup Room ਜਾਂ ਕਿਸੇ ਵੀ ਚੈਟ ਵਿੱਚ ਗਾਲ੍ਹਾਂ, ਭੱਦੇ ਸ਼ਬਦ ਜਾਂ ਕਿਸੇ ਦਾ ਦਿਲ ਦੁਖਾਉਣ ਵਾਲੀਆਂ ਗੱਲਾਂ ਸਖ਼ਤ ਮਨਾ ਹਨ।",
            "2. ਨਿੱਜੀ ਨੰਬਰ ਅਤੇ ਜਾਣਕਾਰੀ ਗੁਪਤ ਰੱਖੋ" to "ਆਪਣਾ ਜਾਂ ਕਿਸੇ ਹੋਰ ਦਾ ਫ਼ੋਨ ਨੰਬਰ, WhatsApp, ਈਮੇਲ, ਪਤਾ ਜਾਂ ਬੈਂਕ/UPI ਵੇਰਵੇ ਪਬਲਿਕ ਚੈਟ ਵਿੱਚ ਸਾਂਝੇ ਨਾ ਕਰੋ।",
            "3. ਸਹਿਮਤੀ ਅਤੇ ਇੱਜ਼ਤ (Follow Request)" to "ਨਿੱਜੀ ਚੈਟ ਸਿਰਫ਼ Follow / Chat Request ਮਨਜ਼ੂਰ ਹੋਣ ਤੋਂ ਬਾਅਦ ਹੀ ਸ਼ੁਰੂ ਹੁੰਦੀ ਹੈ। ਕਿਸੇ 'ਤੇ ਦਬਾਅ ਨਾ ਪਾਓ।",
            "4. ਸਪੈਮ ਤੋਂ ਬਚੋ — Report ਅਤੇ Block ਵਰਤੋ" to "ਗਲਤ ਲਿੰਕ ਜਾਂ ਸਪੈਮ ਨਾ ਭੇਜੋ। ਕਿਸੇ ਵੀ ਸਮੱਸਿਆ ਵੇਲੇ 3-ਡੌਟ ਮੀਨੂ ਤੋਂ ਤੁਰੰਤ Report ਜਾਂ Block ਕਰੋ।"
        )
        "Bengali" -> listOf(
            "1. ভালোবাসা ও ভদ্র ভাষা ব্যবহার করুন" to "GupShup Room বা কোনো চ্যাটে গালিগালাজ, অশ্লীল শব্দ বা কারো মনে আঘাত দেওয়ার মতো কথা সম্পূর্ণ নিষিদ্ধ।",
            "2. ব্যক্তিগত নম্বর ও তথ্য গোপন রাখুন" to "নিজের বা অন্যের ফোন নম্বর, WhatsApp, ইমেইল, ঠিকানা বা ব্যাংক/UPI তথ্য পাবলিক চ্যাটে শেয়ার করবেন না।",
            "3. সম্মতি ও সম্মান (Follow Request)" to "পার্সোনাল চ্যাট কেবল Follow / Chat Request গ্রহণ করার পরই খোলে। কাউকে বিরক্ত করবেন না।",
            "4. স্প্যাম নয় — Report ও Block ব্যবহার করুন" to "ভুয়া লিংক বা স্প্যাম পাঠাবেন না। কোনো সমস্যায় ৩-ডট মেনু থেকে সাথে সাথে Report বা Block করুন।"
        )
        "Tamil" -> listOf(
            "1. அன்பும் மரியாதையும் கொண்ட மொழியைப் பயன்படுத்துங்கள்" to "GupShup Room அல்லது எந்த அரட்டையிலும் தகாத வார்த்தைகள், அவமதிப்பு அல்லது மனதைப் புண்படுத்தும் பேச்சுகள் முற்றிலும் தடைசெய்யப்பட்டுள்ளன.",
            "2. தனிப்பட்ட எண் மற்றும் தகவல்களைப் பாதுகாக்கவும்" to "உங்கள் அல்லது பிறரின் தொலைபேசி எண், WhatsApp, மின்னஞ்சல், முகவரி அல்லது வங்கி/UPI விவரங்களை பொது அரட்டையில் பகிர வேண்டாம்.",
            "3. சம்மதம் மற்றும் மரியாதை (Follow Request)" to "Follow / Chat Request ஏற்ற பிறகே தனிப்பட்ட அரட்டை திறக்கும். யாரையும் தொந்தரவு செய்யாதீர்கள்.",
            "4. ஸ்பேம் வேண்டாம் — Report & Block பயன்படுத்துங்கள்" to "தேவையற்ற லிங்க் அல்லது ஸ்பேம் அனுப்பாதீர்கள். சிரமம் ஏற்பட்டால் 3-புள்ளி மெனுவில் Report அல்லது Block செய்யுங்கள்."
        )
        else -> listOf(
            "1. Pyaar aur Shisht Bhasha (No Abuse)" to "GupShup Room aur kisi bhi chat mein gaali-galoch, ashlil shabd, badtameezi ya kisi ka dil dukhane wali baatein sakht mana hain.",
            "2. Personal Number aur Details Share Na Karein" to "Apna ya kisi aur ka phone number, WhatsApp number, email, ghar ka pata ya bank/UPI details public room ya anjaan logon se kabhi share na karein.",
            "3. Follow Request aur Samman" to "Personal chat sirf Follow / Chat Request accept hone ke baad hi ki ja sakti hai. Kisi ko bhi baar-baar pareshan na karein.",
            "4. Spam Mana Hai — Report & Block Upyog Karein" to "Fake links ya spam bilkul na bhejein. Agar koi niyam tode to chat ke 3-dot menu se turant Report ya Block karein."
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(strings.communityRulesTitle, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("community_rules_screen_back")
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
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = introText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                rules.forEach { (title, body) ->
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
