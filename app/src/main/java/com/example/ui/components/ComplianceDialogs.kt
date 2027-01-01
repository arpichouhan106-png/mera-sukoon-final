package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun PrivacyPolicyDialog(
    selectedLanguage: String = "Hinglish",
    onSelectLanguage: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    var activeLanguage by remember(selectedLanguage) { mutableStateOf(selectedLanguage) }
    val languages = listOf("Hindi", "Hinglish", "English")

    val welcomeText = when (activeLanguage) {
        "Hindi" -> "मेरा सुकून एक सुरक्षित और अपनापन भरा परिवार है—यहाँ सभी के साथ प्यार और सम्मान से बात करें।"
        "English" -> "Mera Sukoon is a safe and warm family—please speak with love and respect with everyone here."
        else -> "Mera Sukoon ek surakshit aur apnapan bhara parivaar hai—yahan sabhi ke saath pyaar aur samman se baat karein"
    }

    val sections = when (activeLanguage) {
        "Hindi" -> listOf(
            "1. प्राइवेसी-फर्स्ट पहचान" to "आपकी Google ईमेल और असली नाम अन्य यूज़र्स को कभी नहीं दिखाया जाता। चैट में केवल आपका चुना हुआ निकनेम, अवतार/डीपी और #SUK चैट आईडी दिखती है।",
            "2. चैट और AI डेटा सुरक्षा" to "GupShup Room, मेरी चैट्स और दिल से सुकून की बातचीत सुरक्षित Firebase Firestore पर सेव होती है।",
            "3. सुरक्षा और नियम" to "अभद्र भाषा को फ़िल्टर ब्लॉक करता है। हर चैट में Report, Block और Clear Chat के विकल्प उपलब्ध हैं।",
            "4. मीडिया और अनुमति" to "प्रोफ़ाइल फ़ोटो चुनने के लिए Android Photo Picker का उपयोग होता है बिना किसी अतिरिक्त स्टोरेज अनुमति के।",
            "5. अकाउंट और डेटा हटाना" to "आप कभी भी प्रोफ़ाइल से अपना नाम/फ़ोटो हटा सकते हैं या 'Delete My Account' से डेटा स्थायी रूप से मिटा सकते हैं।"
        )
        "English" -> listOf(
            "1. Privacy-First Identity" to "Your Google email and real Google name are never shown to other users. Only your chosen Nickname, DP/Avatar, and #SUK Chat ID are visible.",
            "2. Chat & AI Processing" to "Public rooms, Meri Chats, and Dil Se Sukoon messages are stored securely on Firebase Firestore. Replies are powered by Gemini AI and live Owner responses.",
            "3. Safety & Moderation" to "Abusive language is automatically filtered. Report, Block, Unsend/Delete, and Clear Chat tools are available in every chat.",
            "4. Media & Permissions" to "Custom profile photos use Android's zero-permission Photo Picker so only your chosen photo is accessed.",
            "5. Account & Data Deletion" to "You can reset your Nickname/DP anytime or permanently delete your account and chat history using 'Delete My Account'."
        )
        else -> listOf(
            "1. Privacy-First Identity" to "Aapki Google email aur Google account ka real naam dusre users ko kabhi nahi dikhaya jaata. Chat rooms aur private chats mein sirf aapka chuna hua Nickname, DP/Avatar aur generated #SUK Chat ID dikhti hai.",
            "2. Chat & AI Data Processing" to "GupShup Room, Meri Chats aur Dil Se Sukoon conversations secure Firebase Firestore par store hoti hain. Dil Se Sukoon mein replies Gemini AI (aur Owner-live mode mein host) dwara diye jaate hain.",
            "3. Safety & Moderation" to "Abusive bhasha ko built-in filter block karta hai. Har chat ke 3-dot menu mein Report User, Block User aur Clear Chat options uplabdh hain.",
            "4. Media & Permissions" to "Custom DP upload karne ke liye Android Photo Picker ka upyog hota hai jo bina broad storage permission ke sirf aapki chuni hui photo access karta hai.",
            "5. Account & Data Deletion" to "Aap kabhi bhi Edit Profile se apna Nickname aur DP hata sakte hain, ya 'Delete My Account' option se apna account aur chat data permanently delete kar sakte hain."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.PrivacyTip,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Privacy Policy - Mera Sukoon",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = welcomeText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Language / Bhasha:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        languages.forEach { lang ->
                            FilterChip(
                                selected = activeLanguage == lang,
                                onClick = {
                                    activeLanguage = lang
                                    onSelectLanguage(lang)
                                },
                                label = { Text(lang, fontSize = 12.sp) },
                                modifier = Modifier.testTag("language_chip_${lang.lowercase()}")
                            )
                        }
                    }
                }

                sections.forEach { (title, body) ->
                    PolicySection(title = title, body = body)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("privacy_policy_close_button")
            ) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun PolicySection(title: String, body: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun DeleteAccountConfirmDialog(
    isDeleting: Boolean,
    isGuestMode: Boolean,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Default.DeleteForever,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = "Delete My Account?",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isGuestMode) {
                        "Kya aap apna Guest profile aur is session ki saari local chats delete karna chahte hain?"
                    } else {
                        "Kya aap apna Mera Sukoon account permanently delete karna chahte hain? Isse aapka #SUK Chat ID, Nickname, DP, private profile data aur Dil Se Saathi chat history hamesha ke liye delete ho jayegi."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (isDeleting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Deleting account data...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_delete_account_button")
            ) {
                Text("Delete Forever")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isDeleting,
                modifier = Modifier.testTag("cancel_delete_account_button")
            ) {
                Text(com.example.data.LocalAppStrings.current.cancelLabel)
            }
        }
    )
}

@Composable
fun CommunityRulesDialog(
    selectedLanguage: String = "Hinglish",
    onDismiss: () -> Unit
) {
    val introText = when (selectedLanguage) {
        "Hindi" -> "मेरा सुकून एक सुरक्षित, शांत और अपनापन भरा परिवार है। कृपया सभी के साथ प्यार, मर्यादा और सम्मान से बात करें।"
        "English" -> "Mera Sukoon is a warm, safe, and respectful community. Please treat everyone here with kindness, dignity, and care."
        else -> "Mera Sukoon ek surakshit, shant aur apnapan bhara parivaar hai. Kripya sabhi ke saath pyaar, maryada aur samman se baatcheet karein."
    }

    val rules = when (selectedLanguage) {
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
        else -> listOf(
            "1. Pyaar aur Shisht Bhasha (No Abuse)" to "GupShup Room aur kisi bhi chat mein gaali-galoch, ashlil shabd, badtameezi ya kisi ka dil dukhane wali baatein sakht mana hain.",
            "2. Personal Number aur Details Share Na Karein" to "Apna ya kisi aur ka phone number, WhatsApp number, email, ghar ka pata ya bank/UPI details public room ya anjaan logon se kabhi share na karein.",
            "3. Follow Request aur Samman" to "Personal chat sirf Follow / Chat Request accept hone ke baad hi ki ja sakti hai. Kisi ko bhi baar-baar pareshan na karein.",
            "4. Spam Mana Hai — Report & Block Upyog Karein" to "Fake links ya spam bilkul na bhejein. Agar koi niyam tode to chat ke 3-dot menu se turant Report ya Block karein."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Community Rules (Suraksha Niyam)",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = introText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                rules.forEach { (title, body) ->
                    PolicySection(title = title, body = body)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("community_rules_close_button")
            ) {
                Text("Niyam Manzoor Hai / Close")
            }
        }
    )
}
