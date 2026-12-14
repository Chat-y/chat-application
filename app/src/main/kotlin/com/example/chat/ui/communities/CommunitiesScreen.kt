package com.example.chat.ui.communities

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.chats.home.parseAvatarColorHex
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyAvatar
import com.example.chat.ui.kit.ChatyEmptyState
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.kit.ChatyUnreadBadge
import com.example.chat.ui.theme.LocalAppColors
import com.example.chat.ui.theme.LocalThemeConfig

/**
 * The Communities destination.
 *
 * From the frame forensics: a page header that is an icon plus a 24 sp title (component 36, the
 * same shape Calls and Updates use), then a "New community" row, then community rows
 * (component 35). The reference's row pitch is irregular, 88 to 101 dp, so the measured
 * irregularity is not reproduced as a design value: every row here is 88 dp, the low end of what
 * was actually measured.
 *
 * Communities are the groups the app already has. Nothing on this screen reads a field the app
 * does not already hold, and the new-community row opens the app's existing group creation rather
 * than a new flow.
 */
@Composable
fun CommunitiesScreen(
    rows: List<CommunityRow>,
    onOpenCommunity: (CommunityRow) -> Unit,
    onNewCommunity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    Column(modifier = modifier.fillMaxSize().background(colors.background)) {
        CommunitiesHeader()
        if (rows.isEmpty()) {
            ChatyEmptyState(
                icon = ChatyIconId.community,
                title = "No communities yet",
                body = "Communities you join or create will appear here.",
            )
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    NewCommunityRow(onClick = onNewCommunity)
                }
                items(rows, key = { it.id }) { row ->
                    CommunityRowItem(row = row, onClick = { onOpenCommunity(row) })
                }
            }
        }
    }
}

/** Icon plus the page title, 24 sp, the shape the reference gives every tab page. */
@Composable
private fun CommunitiesHeader() {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatyIcon(
            ChatyIconId.community,
            semanticLabel = null,
            color = colors.foreground,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(12.dp))
        ChatyText(
            text = "Communities",
            color = colors.foreground,
            size = 24.sp,
            weight = FontWeight.W700,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NewCommunityRow(onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            ChatyIcon(
                ChatyIconId.add,
                semanticLabel = null,
                color = colors.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            ChatyText(
                text = "New community",
                color = colors.foreground,
                size = 15.sp,
                weight = FontWeight.W600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            ChatyText(
                text = "Start a group you can grow into a community",
                color = colors.foregroundSecondary,
                size = 11.sp,
                weight = FontWeight.W400,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CommunityRowItem(row: CommunityRow, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val theme = LocalThemeConfig.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(88.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChatyAvatar(
            initials = row.initials,
            color = parseAvatarColorHex(row.avatarColorHex, Color(theme.accentColor)),
            edge = 48.dp,
            url = row.avatarUrl,
            contentDescription = null,
        )
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            ChatyText(
                text = row.title,
                color = colors.foreground,
                size = 15.sp,
                weight = FontWeight.W600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            ChatyText(
                text = CommunitiesLogic.memberLabel(row.memberCount),
                color = colors.foregroundSecondary,
                size = 11.sp,
                weight = FontWeight.W400,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (row.unreadCount > 0) {
            Spacer(Modifier.width(12.dp))
            ChatyUnreadBadge(
                count = row.unreadCount,
                color = colors.primary,
                textColor = colors.onPrimary,
            )
        }
    }
}
