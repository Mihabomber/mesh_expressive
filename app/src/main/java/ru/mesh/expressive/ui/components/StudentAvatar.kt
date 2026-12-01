package ru.mesh.expressive.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import coil.compose.AsyncImage
import ru.mesh.expressive.data.model.StudentProfile

val StudentProfile.displayName: String
    get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")

/** Фото ученика, а пока его нет или оно не загрузилось: инициалы или значок человека. */
@Composable
fun StudentAvatar(
    profile: StudentProfile,
    shape: Shape,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium
) {
    var imageShown by remember(profile.avatarUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier.clip(shape).background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        if (!imageShown) {
            val initials = listOfNotNull(profile.firstName.firstOrNull(), profile.lastName.firstOrNull())
                .joinToString("")
            if (initials.isEmpty()) {
                Icon(Icons.Rounded.Person, contentDescription = "Аватар", tint = contentColor)
            } else {
                Text(text = initials, color = contentColor, style = textStyle, fontWeight = FontWeight.Bold)
            }
        }
        if (!profile.avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = profile.avatarUrl,
                contentDescription = "Аватар",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onSuccess = { imageShown = true }
            )
        }
    }
}
