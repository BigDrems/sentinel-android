package com.makersphere.biomapleyte.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.makersphere.biomapleyte.data.LeagueRow
import com.makersphere.biomapleyte.data.SampleData
import com.makersphere.biomapleyte.data.Sighting
import com.makersphere.biomapleyte.data.SightingState
import com.makersphere.biomapleyte.ui.components.Avatar
import com.makersphere.biomapleyte.ui.components.BackHeader
import com.makersphere.biomapleyte.ui.components.BantaySays
import com.makersphere.biomapleyte.ui.components.ChunkyButton
import com.makersphere.biomapleyte.ui.components.ChunkyCard
import com.makersphere.biomapleyte.ui.components.ChunkyStyle
import com.makersphere.biomapleyte.ui.components.CircleIconButton
import com.makersphere.biomapleyte.ui.components.Cream
import com.makersphere.biomapleyte.ui.components.PhotoBlock
import com.makersphere.biomapleyte.ui.components.ScrollPage
import com.makersphere.biomapleyte.ui.components.SentinelIcons
import com.makersphere.biomapleyte.ui.components.StateTag
import com.makersphere.biomapleyte.ui.theme.Brown
import com.makersphere.biomapleyte.ui.theme.BrownDark
import com.makersphere.biomapleyte.ui.theme.BrownSoft
import com.makersphere.biomapleyte.ui.theme.CardWhite
import com.makersphere.biomapleyte.ui.theme.Ink
import com.makersphere.biomapleyte.ui.theme.Line
import com.makersphere.biomapleyte.ui.theme.LineStrong
import com.makersphere.biomapleyte.ui.theme.Muted
import com.makersphere.biomapleyte.ui.theme.ScientificName
import com.makersphere.biomapleyte.ui.theme.Tint

@Composable
fun FeedScreen(onOpenSighting: (String) -> Unit, onLeaderboard: () -> Unit) {
    var tab by remember { mutableStateOf("Nearby") }
    val needsId = SampleData.feed.count { it.state == SightingState.NeedsId }
    val posts = when (tab) {
        "Needs ID" -> SampleData.feed.filter { it.state == SightingState.NeedsId }
        "Following" -> SampleData.feed.filter { it.observer == "Julie L." || it.observer == "Bevis C." }
        else -> SampleData.feed
    }

    ScrollPage(
        header = {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Community", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    CircleIconButton(SentinelIcons.Trophy, "Weekly league", onLeaderboard)
                    Box(Modifier.size(8.dp))
                    CircleIconButton(SentinelIcons.Bell, "Notifications", {})
                }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    listOf("Nearby", "Following", "Needs ID").forEach { t ->
                        val selected = t == tab
                        Column(
                            Modifier.width(IntrinsicSize.Max).clickable(role = Role.Tab) { tab = t }.padding(top = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    t,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) Ink else Muted,
                                )
                                if (t == "Needs ID") {
                                    Text(
                                        "$needsId",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.background(Brown, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Box(
                                Modifier
                                    .padding(top = 8.dp)
                                    .height(3.dp)
                                    .fillMaxWidth()
                                    .background(if (selected) Brown else Color.Transparent),
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            }
        },
    ) {
        posts.forEach { post -> FeedPost(post, onOpen = { onOpenSighting(post.id) }) }
    }
}

@Composable
private fun FeedPost(post: Sighting, onOpen: () -> Unit) {
    val species = SampleData.speciesById(post.speciesId)
    ChunkyCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(post.initials, size = 36.dp, background = if (post.observer.startsWith("J")) BrownSoft else Brown)
                Column(Modifier.weight(1f)) {
                    Text(post.observer, style = MaterialTheme.typography.titleSmall)
                    Text("${post.place} · ${post.time}", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                StateTag(post.state)
            }
            PhotoBlock(post.photo, height = 170.dp, modifier = Modifier.clickable(onClick = onOpen))
            if (species != null) {
                Column {
                    Text(species.name, style = MaterialTheme.typography.titleSmall)
                    Text(species.scientific, style = ScientificName)
                }
            }
            if (post.note.isNotBlank()) Text(post.note, style = MaterialTheme.typography.bodyMedium, color = Ink)
            if (post.state == SightingState.NeedsId) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChunkyButton("Help identify", onClick = onOpen, style = ChunkyStyle.Secondary, height = 44.dp, modifier = Modifier.weight(1f))
                    Row(
                        Modifier
                            .height(44.dp)
                            .border(2.dp, Line, RoundedCornerShape(22.dp))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(SentinelIcons.Comment, contentDescription = "Comments", tint = Ink, modifier = Modifier.size(18.dp))
                        Text("${post.comments}", style = MaterialTheme.typography.bodySmall, color = Ink)
                    }
                }
            }
        }
    }
}

// ---------------- Weekly league ----------------

@Composable
fun LeaderboardScreen(onBack: () -> Unit, onGoSpot: () -> Unit) {
    ScrollPage(
        header = { BackHeader("Weekly league", onBack) },
        bottomBar = { ChunkyButton("Go spot something", onClick = onGoSpot, modifier = Modifier.weight(1f)) },
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
            Tier("Sapling", current = false, locked = false)
            Tier("Hornbill", current = false, locked = false)
            Tier("Tarsier", current = true, locked = false)
            Tier("Eagle", current = false, locked = true)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Tarsier League", style = MaterialTheme.typography.titleMedium)
            Text("Top 5 move up to Eagle League · 3 days left", style = MaterialTheme.typography.bodySmall, color = Muted, textAlign = TextAlign.Center)
        }
        BantaySays("You're 25 pts from the top 3. One more sighting could do it!")

        SampleData.league.forEach { row ->
            LeagueItem(row)
            if (row.rank == 5) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).height(2.dp).background(LineStrong))
                    Text("PROMOTION ZONE ENDS", style = MaterialTheme.typography.labelMedium, color = Brown)
                    Box(Modifier.weight(1f).height(2.dp).background(LineStrong))
                }
            }
        }
        Text(
            "Points come from verified sightings and IDs you help confirm. Locations of threatened species never count toward rankings.",
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Tier(name: String, current: Boolean, locked: Boolean) {
    val size = if (current) 54.dp else 40.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier
                .padding(6.dp)
                .size(size)
                .rotate(45f)
                .background(
                    when {
                        current -> Brown
                        locked -> Tint
                        else -> Color(0xFF8A6E52)
                    },
                    RoundedCornerShape(12.dp),
                )
                .border(3.dp, if (current) BrownDark else LineStrong, RoundedCornerShape(12.dp)),
        )
        Text(name.uppercase(), style = MaterialTheme.typography.labelMedium, color = if (current) Ink else Muted)
    }
}

private val medals = mapOf(
    1 to (Color(0xFFE8C062) to Color(0xFFA8721C)),
    2 to (Color(0xFFD9D4CC) to Color(0xFF9C948A)),
    3 to (Color(0xFFD9A57A) to Color(0xFF9A5E33)),
)

@Composable
private fun LeagueItem(row: LeagueRow) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 3.dp)
            .background(if (row.me) Brown else Line, shape)
            .padding(bottom = 3.dp)
            .background(if (row.me) Cream else CardWhite, shape)
            .border(2.dp, if (row.me) Brown else Line, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val medal = medals[row.rank]
        if (medal != null) {
            Box(
                Modifier.size(30.dp).background(medal.first, CircleShape).border(2.dp, medal.second, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text("${row.rank}", style = MaterialTheme.typography.labelMedium, color = Ink) }
        } else {
            Text("${row.rank}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.size(30.dp).padding(top = 4.dp))
        }
        Avatar(row.initials, background = if (row.me) Brown else BrownSoft)
        Column(Modifier.weight(1f)) {
            Text(row.name, style = MaterialTheme.typography.titleSmall)
            Text(row.place, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Text("${row.points} pts", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Ink)
    }
}
