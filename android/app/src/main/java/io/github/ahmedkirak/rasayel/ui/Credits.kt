package io.github.ahmedkirak.rasayel.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.sp

const val TANZIL_URL = "https://tanzil.net"
const val SITE_URL = "https://rasayel.ahmedkira.dev"
const val PRIVACY_URL = "https://rasayel.ahmedkira.dev/privacy.html"
const val CONTACT_EMAIL = "rasayel@ahmedkira.dev"

/**
 * Credit for the Quran text and font. Tanzil's terms ask for the source to be named
 * and linked, so "tanzil.net" opens in the browser. No INTERNET permission is needed
 * for that: the browser does the loading. With no browser on the phone, tapping does nothing.
 */
@Composable
fun TanzilCredit(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val link = LinkAnnotation.Url(
        TANZIL_URL,
        TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)),
    ) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TANZIL_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    val text = buildAnnotatedString {
        append("نص القرآن من مشروع تنزيل (")
        withLink(link) { append("tanzil.net") }
        append(") بدون تعديل في حروفه، والبسملة اللي في أول كل سورة مش بتظهر كجزء من أول آية، ولا علامة ربع الحزب · خط أميري قرآن.")
    }
    Text(text, color = LocalExtra.current.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = modifier)
}

/**
 * Privacy policy link (Google Play asks for one inside the app too), contact email and the
 * app's version. Links open in the browser / mail app; the app itself still has no INTERNET.
 */
@Composable
fun AboutLinks(version: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val style = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    fun open(uri: String) = LinkAnnotation.Url(uri, style) {
        runCatching {
            val action = if (uri.startsWith("mailto:")) Intent.ACTION_SENDTO else Intent.ACTION_VIEW
            ctx.startActivity(Intent(action, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    val text = buildAnnotatedString {
        withLink(open(PRIVACY_URL)) { append("سياسة الخصوصية") }
        append(" · ")
        withLink(open(SITE_URL)) { append("موقع رسايل") }
        append(" · ")
        withLink(open("mailto:$CONTACT_EMAIL")) { append(CONTACT_EMAIL) }
        append("\nالنسخة $version")
    }
    Text(text, color = LocalExtra.current.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = modifier)
}
