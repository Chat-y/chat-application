package com.example.chat.ui.chats.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.core.theme.ThemeConfig
import com.example.chat.domain.models.UserProfile
import com.example.chat.ui.chats.home.HomeAvatar
import com.example.chat.ui.chats.home.parseAvatarColorHex
import com.example.chat.ui.kit.chatyRiseIn
import com.example.chat.ui.kit.chatySinkOut
import com.example.chat.ui.kit.rememberChatyReduceMotion

/** People who can be mentioned, rising from the composer while a name is being typed. */
@Composable
fun MentionStrip(people: List<UserProfile>, theme: ThemeConfig, onPick: (UserProfile) -> Unit) {
    val reduceMotion = rememberChatyReduceMotion()
    val shown = remember { mutableStateOf(people) }
    SideEffect { if (people.isNotEmpty()) shown.value = people }
    AnimatedVisibility(people.isNotEmpty(), enter = chatyRiseIn(reduceMotion), exit = chatySinkOut(reduceMotion)) {
        Column(
            Modifier.fillMaxWidth().background(Color(theme.surfaceColor)).heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState()).padding(vertical = 4.dp).semantics { paneTitle = "People to mention" },
        ) {
            (people.ifEmpty { shown.value }).forEach { user ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Mention") { onPick(user) }
                        .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeAvatar(user.avatarInitials, parseAvatarColorHex(user.avatarColorHex, Color(theme.accentColor)), 36f, "circle", url = user.avatarUrl)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(user.displayName, color = Color(theme.primaryTextColor), fontSize = 15.sp, fontWeight = FontWeight.W600, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("@${user.username}", color = Color(theme.secondaryTextColor), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
