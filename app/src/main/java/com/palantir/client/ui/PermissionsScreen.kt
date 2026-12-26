package com.palantir.client.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.palantir.client.PermissionItem
import com.palantir.client.ui.theme.PalantirAccent
import com.palantir.client.ui.theme.PalantirBg
import com.palantir.client.ui.theme.PalantirCard
import com.palantir.client.ui.theme.PalantirMuted
import com.palantir.client.ui.theme.PalantirOk
import com.palantir.client.ui.theme.PalantirText
import com.palantir.client.ui.theme.PalantirWarn

@Composable
fun PermissionsScreen(
    items: List<PermissionItem>,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PalantirBg)
            .padding(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Назад",
                color = PalantirAccent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Spacer(Modifier.weight(1f))
            Text("Разрешения", color = PalantirText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Нажмите пункт — откроется нужное меню Android или MIUI.",
            color = PalantirMuted,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PalantirCard)
                        .clickable(onClick = item.open)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, color = PalantirText, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(item.subtitle, color = PalantirMuted, fontSize = 13.sp)
                    }
                    Text(
                        text = when {
                            item.id == "app" || item.id == "autostart" -> "Открыть"
                            item.granted -> "Выдано"
                            else -> "Выдать"
                        },
                        color = when {
                            item.id == "app" || item.id == "autostart" -> PalantirAccent
                            item.granted -> PalantirOk
                            else -> PalantirWarn
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
