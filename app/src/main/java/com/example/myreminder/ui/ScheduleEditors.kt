package com.example.myreminder.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.myreminder.domain.Category
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryPicker(
    value: Category?,
    categories: List<Category>,
    wrap: Boolean = false,
    chooseAll: (() -> Unit)? = null,
    choose: (Category) -> Unit
) {
    val chips: @Composable () -> Unit = {
        if (chooseAll != null) {
            FilterChip(selected = value == null, onClick = chooseAll, label = { Text("すべて") },
                modifier = Modifier.heightIn(min = 48.dp))
        }
        categories.forEach { category ->
            FilterChip(selected = category.name == value?.name, onClick = { choose(category) },
                leadingIcon = { Icon(categoryIcon(category), contentDescription = null, Modifier.size(18.dp)) },
                label = { Text(category.label) },
                modifier = Modifier.heightIn(min = 48.dp))
        }
    }
    if (wrap) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) { chips() }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) { chips() }
    }
}

@Composable
internal fun SwitchRow(title: String, checked: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = change).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun DateField(label: String, value: LocalDate, change: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    OutlinedButton(onClick = {
        DatePickerDialog(context, if (dark) android.R.style.Theme_Material_Dialog else android.R.style.Theme_Material_Light_Dialog,
            { _, year, month, day -> change(LocalDate.of(year, month + 1, day)) },
            value.year, value.monthValue - 1, value.dayOfMonth).show()
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(value.format(DateTimeFormatter.ofPattern("yyyy/MM/dd")), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
