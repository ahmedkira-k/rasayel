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
        append(") بدون تعديل في حروفه، والبسملة اللي في أول كل سورة مش بتظهر كجزء من أول آية · خط أميري قرآن.")
    }
    Text(text, color = LocalExtra.current.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = modifier)
}
